# TECHNOLOGY-021: Centralized constants and externalized configuration

**Status:** Accepted  
**Date:** 2026-12-17  
**Amended:** 2026-12-22: configuration prefix of shared libraries (ARCHITECTURE-015).  
**Scope:** Backend applications (`core-app`, `bff-app`), BC and BFF Gradle projects, the web frontend, local development and future Kubernetes/Helm deployment  
**Supersedes:** none  
**Related:** ARCHITECTURE-001, -005, -007, -011, -012, -013, -014; TECHNOLOGY-007, -013, -014, -017, -018, -020  

## Context
The backend has two deployables: `core-app` (composes the BC libraries, ARCHITECTURE-007) and `bff-app`. The web app is a separate Angular artifact (TECHNOLOGY-017). Kubernetes is only a direction (TECHNOLOGY-013); no Helm chart or manifest exists.

Current state:
- Each app has one `application.yml`. Deployment-dependent values are explicit `${LIQIDATOR_*}` placeholders without defaults, so a missing value stops startup (issuer URI, gRPC TLS bundle, BFF client secret, core gRPC target).
- Each app has an `application-local.yml` for the `local` profile used by `run.sh` and `compose.yaml`. It holds both behavior changes (plaintext gRPC, a session cookie without `Secure`) and local values (ports, localhost URLs).
- Local secrets come from the git-ignored `.env`; `.env.example` lists the names with dummy values.
- `liqidator.users.datasource.*` is bound directly onto a `HikariDataSource` in `core-app` (`UsersPersistenceConfiguration`, TECHNOLOGY-014). `liqidator.bff.core.deadline` is read with `@Value` and a hidden `5s` default (`UsersClient`). Neither is documented, and no configuration metadata is generated.
- Test resources set dummy values (`test-secret`) for test contexts.
- The web app has no environment files and no runtime configuration; it calls relative `/api` paths, proxied by the dev server.
- Constants are few and live in the class that uses them (`User.EMAIL`, `UsersClient.AUTHORIZATION`).

Without a rule, configuration would drift into scattered `@Value` injections, per-environment profile files and undocumented keys, and constants into global holders that cut across BC boundaries.

## Decision

### 1. Classification
Every meaningful value is one of four kinds. The kind decides where it lives.

| Kind | Meaning | Changed by | Lives in |
|---|---|---|---|
| Domain constant | A business concept, invariant or rule (a limit, a fixed identifier, a classification) | Code change | The owning BC's domain type |
| Technical constant | A stable technical value independent of the environment (protocol header name, package name, internal identifier) | Code change | The component that owns it |
| Application configuration | May differ per deployment, environment or operational need (URLs, timeouts, retries, pool sizes, feature switches, operational limits) | Deployment | Externalized configuration |
| Secret | Configuration whose disclosure harms security (passwords, client secrets, API keys, tokens, private keys) | Deployment, via a secret store | Externalized secret, never in Git |

Rules:
- A value MUST be classified by what changes it, not by its type. A business limit that operations want to tune per environment is configuration; a limit that defines the business rule is a domain constant. If the owner is unclear, the business ADR of the BC decides; if none does, ask a human.
- Values agreed with an external system (OIDC client id, token audience) are configuration when another deployment could need a different value (TECHNOLOGY-007 allows other OIDC providers).

### 2. No magic constants
- Production code MUST NOT contain a literal whose meaning is not obvious at its point of use. Such a value MUST get a descriptive name or move into a type that gives it meaning.
- Code SHOULD NOT name trivial literals. Acceptable without a name: `0`, `1`, `-1` in arithmetic, indexing and control flow; booleans; the empty string where its meaning is plain; a literal used once with a self-explanatory argument name or comment; literals in tests that are themselves the subject of the test.
- A constant that only renames its value (`ONE = 1`, `SLASH = "/"`) MUST NOT be introduced.

### 3. Constant ownership
- A constant MUST live with the component that owns its meaning: a BC, the BFF, the web app, or a published contract. There MUST NOT be a global constants class or a shared constants module.
- Prefer, in order: a domain type that carries the value (value object, enum, record); a `private static final` field in the single class that uses it; a field in the most specific type of the owning package, with the narrowest visibility that works.
- A constant used by several classes of one component SHOULD be grouped by responsibility in an existing type of that component; a separate `*Constants` class is a last resort and MUST be named after its topic, not after "constants" in general.
- Domain constants MUST stay in the BC's `domain` packages (ARCHITECTURE-013). Constants in a BC's internal packages MUST NOT be used by other BCs or the BFF; Spring Modulith verification enforces this.
- A value shared across BCs, or between BFF and core, MUST be part of a published contract: the BC `api` package (ARCHITECTURE-005), protobuf (`contracts/`, TECHNOLOGY-008) or OpenAPI (`contracts/external/`). Duplicating it by hand on both sides is not allowed.

### 4. Configuration ownership and binding (Java)
- Each deployable owns its configuration entry point: one `application.yml` per app (Section 6).
- Each module owns its configuration contract under its own prefix: `liqidator.<bc>.*` for a BC (even when, like the datasource, the BC's configuration is wired in `core-app` per TECHNOLOGY-014), `liqidator.bff.*` for the BFF, `liqidator.<library group>.*` for a shared library (`liqidator.reliability.*`, ARCHITECTURE-015). No module reads another module's prefix.
- New application configuration MUST be bound to a typed, immutable `@ConfigurationProperties` record with constructor binding, validated with Bean Validation (`@Validated`, `@NotNull`, `@Positive`, `@DurationMin` and the like), so invalid or missing values stop startup.
- Properties records MUST NOT live in `domain` or `api`. They live in the layer of the adapter that consumes them (`infrastructure.*`), or in `application` when a use case needs an operational value; ARCHITECTURE-013 is unchanged. Domain code receives plain values or value objects through constructors or method parameters.
- Production code MUST NOT use `@Value` for application configuration and MUST NOT read `System.getenv` or `System.getProperty`. Spring's externalized configuration is the only access path. Tests MAY use `@Value` to read test-context values.
- Binding Spring's or a library's own properties (`spring.*`, Hikari via `@ConfigurationProperties` on a `@Bean`) is allowed; those keys are documented per Section 10.
- Defaults MUST be explicit (in the properties record or `application.yml`, never hidden in a placeholder default inside code), safe for production, and documented. Required secrets and environment-specific endpoints MUST NOT have defaults: they stay unresolved placeholders or `@NotNull` fields, so startup fails when they are missing.
- Configuration is read at startup. Every change needs a restart (in Kubernetes, a rolling restart). Runtime refresh is out of scope.

### 5. Environments: build once, deploy anywhere
- One backend image per app and one web artifact serve every environment: local, development, integration test, UAT, production and ephemeral environments.
- A new environment MUST NOT require changing source code, rebuilding an artifact, adding a Spring profile or copying a configuration file. It needs new deployment values (Section 7) and its infrastructure (database, identity provider realm, secrets).
- Spring profiles MAY switch genuinely different behavior. They MUST NOT be the mechanism for environment values. Profiles named after an environment (`dev`, `test`, `uat`, `prod`, ...) MUST NOT be added.

**Exception: the `local` profile.** It is deliberate and narrowly scoped; it does not relax the rules above.
1. `local` exists only for developer machines (`run.sh`, `compose.yaml`) and MUST NOT be activated in any deployed environment, ephemeral ones included.
2. Both apps keep their `application-local.yml`, including local ports, localhost URLs, plaintext gRPC and the HTTP-compatible session cookie.
3. No other profile may carry environment values.
4. Local-only insecure settings (plaintext gRPC, cookie without `Secure`, `start-dev` Keycloak) MUST NOT reach a deployed environment. This needs an enforceable safeguard, to be implemented with the first deployment (Migration, step 6): for example, the Helm values schema rejects a profile list containing `local`, and the deployed defaults keep TLS and secure cookies on, as `application.yml` does today.
5. Every property in `application-local.yml` MUST be documented per Section 10, like any other property.
6. Test resources (`src/test/resources`) are not an environment; they MAY set fixed test values and clearly fake secrets.

### 6. Spring Boot property and variable naming
- `application.yml` is the single entry point per app. Environment-specific copies (`application-dev.yml`, `application-prod.yml`, ...) MUST NOT be added; `application-local.yml` is the exception in Section 5.
- Keys are lowercase kebab-case and hierarchical: `liqidator.<owner>.<group>.<name>`, for example `liqidator.bff.core.deadline`.
- **Required deployment values** (no safe default) appear in `application.yml` as a placeholder without default, `key: ${LIQIDATOR_<NAME>}`, as today. The placeholder makes the deployment contract visible in one file and fails fast.
  - `<NAME>` SHOULD be the relaxed-binding form of the key without the `liqidator` prefix (`liqidator.users.datasource.password` → `LIQIDATOR_USERS_DATASOURCE_PASSWORD`).
  - One variable MAY feed several keys when they must carry the same value (`LIQIDATOR_OIDC_ISSUER_URI` sets the BFF client provider and the core resource server); its documentation names every key.
  - Existing names (`LIQIDATOR_OIDC_ISSUER_URI`, `LIQIDATOR_GRPC_SSL_BUNDLE`, `LIQIDATOR_BFF_CLIENT_SECRET`, `LIQIDATOR_CORE_GRPC_TARGET`, `LIQIDATOR_USERS_DB_PASSWORD`) are kept; renaming one is a configuration-contract change (Section 12).
- **Optional values with a documented default** need no placeholder. They are overridden through Spring's relaxed binding: uppercase, `.` → `_`, `-` removed. `liqidator.bff.core.deadline` → `LIQIDATOR_BFF_CORE_DEADLINE`.
- **Where relaxed binding does not give the expected name:**
  - Dashes are removed, not turned into `_`: `jdbc-url` → `JDBCURL` (`LIQIDATOR_USERS_DATASOURCE_JDBCURL`). Prefer single-word segments for new keys; otherwise use an explicit placeholder with a readable name.
  - List elements need indexes (`..._0_`, `..._1_`); map keys containing dots, dashes or uppercase letters cannot be expressed. Use an explicit placeholder per value, or a mounted configuration file (Section 7).
  - Placeholder names inside Spring's own values (`{baseUrl}` in `redirect-uri`) are not variables and are left as they are.

### 7. Kubernetes and Helm readiness
Helm is the preferred deployment-configuration mechanism once the apps are deployed to Kubernetes. This section is the target; no chart is part of this decision.
- Helm values are the single source of deployment-specific configuration. Layers: a shared `values.yaml` with safe defaults; one override file per environment containing only what differs; optional overrides for a single deployment (an ephemeral environment). Environment files MUST NOT copy the full configuration.
- Mapping: a value key `<app>.env.<NAME>` sets container variable `<NAME>` on that app (`core.env.LIQIDATOR_OIDC_ISSUER_URI`). Using the variable name itself as the key keeps the property → variable → Helm value mapping mechanical and searchable. Non-sensitive values are rendered into a ConfigMap and injected as variables.
- Secrets are referenced, never stored: `<app>.secretEnv.<NAME>: { secretName, key }` renders a `secretKeyRef`. Committed values files MUST NOT contain secret values.
- Structured configuration that variables cannot express (Section 6) MAY be rendered into a mounted file read through `spring.config.import` (an `optional:configtree:` or file location); the application still sees ordinary Spring properties.
- Application code MUST NOT depend on Kubernetes or Helm APIs for configuration. Spring Cloud Config, Spring Cloud Kubernetes and similar libraries MUST NOT be introduced without a demonstrated need and a new ADR.

### 8. Secrets
- Secrets MUST NOT be hardcoded, committed, built into an image or web artifact, stored in plaintext in committed Helm values, logged, or sent to a frontend.
- Secrets reach an app only as externalized configuration (variables or mounted files from a secret store). Their keys are documented like any property and marked sensitive.
- Local development keeps secrets in the git-ignored `.env` (`.env.example` holds only dummy values). Test resources MAY contain clearly fake values.
- Kubernetes Secrets are only base64-encoded. Before production the deployment MUST provide encryption at rest, least-privilege RBAC for reading Secrets, a rotation procedure, and SHOULD use external secret management where appropriate. The product is a later decision; none is selected here.

### 9. Web frontend runtime configuration
- The web artifact MUST be environment-independent. Angular build-time environment files (`environment.*.ts` with `fileReplacements`) MUST NOT carry environment values.
- Today the app needs no runtime configuration: it uses relative URLs to the BFF on the same origin. When public configuration becomes necessary, it MUST be supplied at deployment (for example a `config.json` served beside the app and loaded once at startup) and documented per Section 10. How the app is served in production is still open (`docs/open-questions.md`); that decision fixes where the file comes from.
- Frontend configuration is public by definition and MUST NOT contain secrets.
- Backend-owned business rules MUST NOT be copied into independently maintained frontend constants. When the UI needs one (a limit, whether an action is allowed), the BFF provides it through the page API (ARCHITECTURE-014). Frontend-owned UI constants stay in the web app.

### 10. Configuration documentation (mandatory)
An undocumented property is not accepted. Documentation lives at one authoritative place per property and is not copied elsewhere.

Each property is documented with: purpose and effect on behavior; type and format; required or optional; default; allowed values and constraints; unit; whether it differs per environment; whether it is sensitive; operational impact of a change; environment variable; Helm value. To avoid redundancy:
- Restart is always required (Section 4) and need not be repeated per property.
- The environment variable and Helm value follow mechanically from Sections 6 and 7 and are written out only when they deviate (shared variable, explicit placeholder name, mounted file).
- Type, default and constraints are documented by the typed record and its Bean Validation annotations where those exist.

Where the documentation lives:
- **Own properties (`liqidator.*`):** Javadoc on the `@ConfigurationProperties` record (class purpose, and each component via `@param` or field Javadoc), which Spring Boot's configuration processor turns into metadata. Adopting the processor is a dependency change (Migration, step 3).
- **Spring or library properties set in `application.yml` or `application-local.yml`:** a comment next to the key giving why it is set, what the value means, and the deployment variable if it is a placeholder. Spring documents the key itself.
- **Local and test values:** `.env.example` comments describe each local variable; test resource files explain why test values differ.
- **Helm (when charts exist):** a comment above every value in `values.yaml`, a `values.schema.json` for types and required values, and a comment explaining any unusual value in an environment override.
- **Web runtime configuration (when it exists):** one documented typed interface for the configuration file, marked as public.

### 11. Discoverability
Operators and developers find every property from the authoritative sources: `application.yml` (the deployment contract and its placeholders), the generated configuration metadata, `values.yaml` and its schema. A configuration reference SHOULD be generated from these sources; a hand-maintained catalog MUST NOT be created.

### 12. Configuration lifecycle
- Adding, changing, deprecating, renaming or removing a property updates its documentation, `.env.example`, the Helm values and schema (when they exist) and the tests in the same change, and is reviewed together with them.
- A rename or removal of a deployed property is a contract change: keep the old key working for at least one release where practical (Spring Boot deprecation metadata with a replacement), and note the deployment impact in the pull request.

### 13. Verification and enforcement
| Rule | How | Status |
|---|---|---|
| Module boundaries; internal constants not used across BCs | Spring Modulith, `ArchitectureTest`, `verifyProjectGraph` | Automated today |
| Required configuration fails fast | Unresolved placeholders and `@Validated` records stop startup; context tests per app | Automated today for placeholders |
| No `@Value` / `System.getenv` / `System.getProperty` in production code; properties records not in `domain` or `api` | ArchUnit rules in the existing architecture tests | Automatable without new tools (Migration, step 2) |
| Binding and validation of each properties record | `ApplicationContextRunner` or context tests: valid values bind, invalid and missing values fail | Automatable without new tools |
| Every `liqidator.*` property has a description | A test over the generated metadata | After the configuration processor is adopted |
| No hardcoded secrets in the repository | Secret scanning in CI | Needs a tool decision |
| Suspicious magic numbers | Static analysis with configurable exceptions (for example Checkstyle `MagicNumber`, out of scope in TECHNOLOGY-020) | Needs a tool decision; until then review |
| Helm values valid; `local` profile never deployed | `helm lint` with `values.schema.json` | When charts exist |
| Classification, ownership, naming, meaningful documentation | Pull request review against this ADR | Review |
| Whether a literal is "magic" | Reviewer judgment, guided by Section 2 | Judgment |

Automated rules MUST allow the exceptions of Section 2 and SHOULD start as narrow rules; a rule with many false positives is reduced rather than suppressed piecemeal.

### 14. Architecture compatibility
- BC ownership and Modulith boundaries hold: each BC owns its constants and configuration prefix; nothing crosses a boundary except published contracts.
- Dependency direction holds: domain stays plain Java and receives values; Spring binding stays in application or infrastructure.
- Frontend and backend deploy independently; neither embeds the other's configuration.
- Extraction stays possible: a BC's prefix, properties records and documentation move with it into its own `application.yml` and chart.
- No shared configuration service or distributed configuration infrastructure is introduced.

## Alternatives
- **One global constants module:** simple to find, but couples every BC to one module, invites leaking internal values across boundaries and blocks extraction. Rejected.
- **Constants scattered where first written:** no structure, duplicates drift. Rejected in favor of ownership-based placement.
- **`@Value` everywhere:** no type, no validation, hidden defaults and no metadata. Rejected for typed properties.
- **Direct `System.getenv` in code:** bypasses Spring's precedence, profiles and tests. Rejected.
- **A build per environment (frontend environment files, Maven/Gradle profiles):** the artifact tested is not the one deployed, and a new environment needs a build. Rejected.
- **`application-<env>.yml` per environment:** full copies drift, and environments become code changes. Rejected; `local` is the single scoped exception.
- **Spring Cloud Kubernetes or similar:** ties the app to Kubernetes APIs and RBAC for what variables and mounted files already do. Rejected until there is a need.
- **A configuration server now (Spring Cloud Config, Consul):** runtime coupling and an extra service for two deployables. Rejected as premature.
- **A hand-written configuration catalog:** a second copy that drifts. Rejected for generated documentation.

## Consequences
- One place per app shows the deployment contract; missing or invalid configuration stops startup instead of failing later.
- New environments are a deployment concern only.
- Properties records and their Javadoc add some code compared with `@Value`.
- Generated metadata needs a new annotation processor (from the Spring Boot BOM) in the locks and verification metadata.
- Secret scanning and magic-number analysis remain review-only until tools are chosen in separate decisions.
- The `local` exception keeps a second profile file per app; its safety depends on the deployment safeguard still to be built.
- Helm conventions are fixed before the chart exists; the first chart may show they need adjusting, which needs an amendment of this ADR.

## Verification
Changes require review against this ADR. Section 13 lists the automated checks; each is added with the migration step that introduces it, and none weakens the existing build checks.

## Migration
New code complies from acceptance on. Existing code is migrated incrementally, in this order, each step a separate change and none a large refactoring on its own:
1. **Secrets:** confirm no secret is hardcoded or committed (today none is known outside clearly fake test values).
2. **Code rules:** ArchUnit rules for `@Value`, environment access and properties placement.
3. **Documentation tooling:** adopt `spring-boot-configuration-processor` (dependency change per `docs/README.md`) and check that record-component Javadoc appears as descriptions in the generated metadata; if it does not, document on the fields the processor reads.
4. **Existing properties:** move `liqidator.bff.core.deadline` from `@Value` to a documented, validated BFF properties record with an explicit default; document `liqidator.users.datasource.*`; document every key and placeholder in both `application.yml` and `application-local.yml`; review `client-id` and `audiences` against Section 1.
5. **Constants:** fix magic constants when the surrounding code is touched.
6. **Deployment:** with the first Helm chart: values layout, `values.schema.json`, secret references, the safeguard against `local` in deployed environments, `helm lint` in CI.
7. **Tool decisions:** secret scanning and magic-number analysis, each in its own ADR.
