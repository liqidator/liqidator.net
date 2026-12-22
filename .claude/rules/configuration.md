# Constants and configuration

Decision: TECHNOLOGY-021 (`docs/adr/technology/021-constants-and-configuration.md`). The ADR has the full rules; this is the checklist.

- Classify each value: domain constant, technical constant, application configuration or secret (Section 1).
- No magic literals whose meaning is not obvious; no constants that only rename a value (`ONE = 1`). Trivial literals stay literals.
- Constants live with their owner: a domain type first, then the single class that uses them. No global constants class or module. Cross-BC or BFF/core values only through published contracts (`api`, protobuf, OpenAPI).
- Own configuration: an immutable `@ConfigurationProperties` record under `liqidator.<bc|bff>.*` (shared library: `liqidator.<library group>.*`), validated with Bean Validation, in `application` or `infrastructure`, never in `domain` or `api`.
- Never `@Value` for configuration or `System.getenv`/`System.getProperty` in production code.
- No defaults for secrets or environment endpoints: leave `${LIQIDATOR_<NAME>}` without a default so startup fails.
- One `application.yml` per app. No new profiles or `application-<env>.yml`; `local` is the single developer-only exception and never runs in a deployed environment.
- Every property is documented in the same change (record Javadoc, or a comment next to Spring keys in YAML; `.env.example` for local variables). No hand-written catalog.
- The record's `@param` text becomes the metadata description: plain sentences, no `{@code}`. A module with its first record adds `annotationProcessor(platform(project(":platform")))` and `annotationProcessor(libs.spring.boot.configuration.processor)` and turns off incremental `compileJava` (as in `bff/gateway`; an incremental compile drops the descriptions), then relocks.
- Secrets never in Git, images, logs or the frontend. Local secrets live in `.env`. A fake value a scanner flags goes into `.gitleaks.toml`; a real one is rotated first (TECHNOLOGY-022).
- Frontend: no `environment.*.ts` per environment, no secrets, no copies of backend business rules.
