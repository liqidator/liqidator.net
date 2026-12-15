# User management vertical slice: design

**Date:** 2026-12-15
**Status:** Awaiting human approval (revised after architecture review)
**Base:** latest `origin/main`, after `feature/users-jpa` (Users BC with Spring Data JPA behind a port) has merged (human decision, 2026-12-15; matches the `develop-feature` skill).

## Intent
A walking skeleton that proves every layer of the platform works end to end with real authentication:
Angular web app → BFF (HTTP, session cookie) → core (gRPC, user token) → Users BC → PostgreSQL `users` schema.

The flow it must support, driven by a logged-in user:
1. Create a user.
2. Display the created user.
3. Delete the user (soft delete).
4. Create a user with the same attributes again; it gets a new UUID.

Success: one Playwright test performs exactly these four steps after a real Keycloak login, and `./backend/gradlew -p backend build` stays green with no structural check weakened.

## Goals
- First real BFF endpoints, first gRPC server and client, first Angular app, first login: each in its smallest complete form.
- Users BC gains lookup and soft delete; register is reused unchanged.

## Non-goals
- User list, search, update or photo.
- Permission model in the Authorization BC (temporary rule below).
- Mobile client and bearer-token path of ARCHITECTURE-012.
- Multi-instance BFF session store (remains an open question; one BFF instance).
- Identity first-login workflow (IDENTITY-005) and provider links. Users created here have no identity link.
- Running the end-to-end test or building the web app in CI (documented gap).
- TLS/mTLS between BFF and core in local runs (documented gap; TECHNOLOGY-008 still applies to deployment).
- How the SPA is served same-origin in production (open question).

## Anti-goals (fails even if it works)
- Any unauthenticated BFF or core endpoint or gRPC service other than explicitly listed health probes (ARCHITECTURE-012).
- Tokens in browser storage or in any BFF response; the browser holds only the session cookie.
- A hard delete, or any `UserDeleted` event (USERS-004 as amended).
- A Gradle edge from BFF to BC, BC internals reached from outside, or a weakened `verifyProjectGraph`, `verifyPackageLayout`, `verifyLocksMatchCatalog`, `verifyProtoContracts` or `ArchitectureTest`.
- JPA entities or domain types in the proto or the public HTTP contract (ARCHITECTURE-005, TECHNOLOGY-008).
- Local relaxations (plaintext gRPC, non-Secure cookie) active outside an explicit local profile.

## Prerequisites: human decisions and ADRs
Agreed in conversation; the human records them. Implementation must not write or change ADRs.
1. **USERS-004 amendment:** delete is a soft delete via `deleted_at`; deleted users are never shown; no `UserDeleted` event; retention stays undecided.
2. **Web frontend framework: Angular** (closes the open question in `docs/open-questions.md`).
3. **Spring gRPC and Spring Security** implement TECHNOLOGY-008 and ARCHITECTURE-012 (BFF: OIDC login with `oauth2-client`; core: JWT validation with the resource-server support).
4. **Temporary authorization rule:** any authenticated user may create, view and delete users. To be replaced by an Authorization BC decision.
5. **TECHNOLOGY-016** (persistence strategy, currently Proposed on `docs/persistence-strategy`) accepted, since this slice follows it.

TECHNOLOGY-012 (JUnit and Testcontainers, Proposed) is explicitly accepted for this slice by the human (2026-12-15).

**Gate:** the plan's first step checks that `feature/users-jpa` has merged and that the five decisions are recorded on `main`; if not, it stops and asks.

## Approaches considered
1. **Spring gRPC + Spring Security (chosen by the human).** Generated stubs from `users.proto`; gRPC server in core, client in BFF; JWT validation and OIDC login from Spring Security. Least hand-written security code. Since Boot 4.1, Spring Boot itself auto-configures the gRPC server and client, so versions come from the Boot 4.2.0 BOM; confirm the starters resolve before relying on them.
2. **Plain grpc-java with hand-written interceptors.** No Spring gRPC dependency, but more code and hand-written security-critical token handling.
3. **BFF as HTTP gateway to the core.** Dropped: ARCHITECTURE-006/008 require gRPC/protobuf for BFF → core.

## Design

### Users BC (`bc:users`)
- Migration `V2__add_user_deleted_at.sql`: `deleted_at timestamptz` nullable on `app_user`. V1 is not touched. `UserEntity` maps the column.
- Public API (module root package), additions to `UsersFacade`:
  - `Optional<UserProfile> find(UUID userId)`: empty when unknown or deleted.
  - `void delete(UUID userId)`: sets `deleted_at` once; the row stays. Deleting an already-deleted user succeeds and changes nothing (retry-safe). Unknown id throws a not-found exception from the public API package.
  - `UserProfile` is a new record in the root package (`userId, email, firstName, lastName`); the domain `User` stays internal.
- `register` is unchanged, including its idempotency per `registrationId`. A retry with the `registrationId` of a since-deleted user returns that deleted user's id; the BFF and SPA handle that (see BFF).
- Repository port gains a lookup of active users and a mark-deleted operation; the JPA adapter implements both, with transactions qualified `usersTransactionManager` (TECHNOLOGY-016 §10).
- Time comes from an injected `Clock`; core-app provides the `Clock` bean (none exists yet).
- Recreate needs no new code: a new `registrationId` gives a new UUID, and email is non-unique (USERS-002).

### Contract (`contracts/integration/proto/users/v1/users.proto`)
Additive only, so `buf breaking` against `main` passes:
- `GetUserResponse` gains `first_name = 3`, `last_name = 4`.
- `rpc CreateUser(CreateUserRequest) returns (CreateUserResponse)`: `registration_id, email, first_name, last_name` → `user_id`.
- `rpc DeleteUser(DeleteUserRequest) returns (DeleteUserResponse)`: `user_id` → empty.
- UUIDs travel as strings.

New Gradle project `:contracts:users`, with its project directory under `backend/` (so `verifyProjectGraph` stays satisfied); only its proto source directory points at `contracts/integration/proto`. It generates Java messages and gRPC stubs into `build/`, so `verifyPackageLayout` (which scans `src/*/java`) needs no new rule. The protoc and gRPC plugin artifact versions come from the version catalog (TECHNOLOGY-002, `verifyLocksMatchCatalog`). `contracts/integration/README.md` and `docs/implementation-gaps.md` are updated: stubs are now wired.

### Core (`bc:users` and `apps:core-app`)
- **In `bc:users`:** the gRPC inbound adapter for `UsersService`, package `net.liqidator.app.core.users.internal.grpc`, calling `UsersFacade` only. `bc:users` depends on `:contracts:users`. (`verifyPackageLayout` forbids core-app sources under a BC package.)
- **In `apps:core-app`, root package `net.liqidator.app.core`:** the security and gRPC server configuration and the `Clock` bean. No new subpackage, since `ArchitectureTest.detectsAllBoundedContexts` treats every direct subpackage as a module.
- Token validation lives in this security configuration (decided 2026-12-15): it knows only an issuer URL and an audience, with no Keycloak types or SDK, so it is transport security, not provider integration. Identity's provider-neutral port (IDENTITY-001, TECHNOLOGY-007) keeps provider linking and brokering. The same holds for the BFF's OIDC client configuration.
- Every call requires a valid user access token in the `authorization` metadata: signature (issuer JWKS), issuer, audience includes the core client, expiry.
- **Authorization:** the core enforces the temporary rule (authenticated = allowed) itself, marked `shortcut: any authenticated user may manage users, replace with an Authorization BC check`. The BFF does not replace this check (ARCHITECTURE-005, -012).
- **Other gRPC services:** reflection is disabled. The gRPC health service is disabled in this slice (health probes are decided in Phase 7). No other service is registered.
- Status mapping: invalid input → `INVALID_ARGUMENT`; `GetUser` of an unknown or deleted user → `NOT_FOUND`; `DeleteUser` of an already-deleted user → `OK` (retry-safe), of an unknown id → `NOT_FOUND`; no/invalid token → `UNAUTHENTICATED`.
- Plaintext gRPC only in an explicit `local` profile; the default requires TLS settings.

### BFF (`bff:gateway`, `apps:bff-app`)
- Controllers, gRPC client and security configuration live in `bff:gateway` under `net.liqidator.app.bff.gateway`; `apps:bff-app` stays a thin launcher.
- Login: OIDC authorization code with Keycloak via `oauth2-client`; tokens stay in the server-side session (in-memory, one instance). Session cookie HttpOnly, SameSite=Lax, Secure; Secure is relaxed only in the `local` profile.
- Logout: `POST /logout` ends the BFF session and performs OIDC RP-initiated logout at Keycloak, so the next login asks for credentials.
- CSRF: cookie-to-header (`XSRF-TOKEN` / `X-XSRF-TOKEN`), which Angular's HttpClient supports natively.
- Unauthenticated API calls get `401`, not a redirect; the SPA starts the login itself.
- Public HTTP contract, OpenAPI in `contracts/external/users-v1.yaml` (versioned `/api/v1`):
  - `POST /api/v1/users` `{registrationId, email, firstName?, lastName?}` → `201 {userId}` with `Location`. If the core returns the id of a since-deleted user (retried `registrationId`), the BFF answers `409` and the SPA starts a new form with a new `registrationId`.
  - `GET /api/v1/users/{userId}` → `200 {userId, email, firstName, lastName}` or `404`.
  - `DELETE /api/v1/users/{userId}` → `204` (also when already deleted) or `404` (unknown id).
  - `POST /logout` as above.
- No code generation from the OpenAPI file: BFF controllers and Angular types are hand-written; BFF web-layer tests validate requests and responses against the OpenAPI file.
- gRPC client: attaches the logged-in user's access token (refreshed if expired) and a deadline to every call.
- Error mapping to Problem Details: `INVALID_ARGUMENT`→400, `NOT_FOUND`→404, `DEADLINE_EXCEEDED`→504. A core `UNAUTHENTICATED` while the BFF session is valid means misconfiguration, not a logged-out user: it maps to `502`, never `401`, so the SPA cannot loop through login. Anything else→502.
- BFF holds no domain state (ARCHITECTURE-002) and has no Gradle dependency on any BC.

### `verifyHttpContracts` (ARCHITECTURE-011, decided 2026-12-15)
New task in `backend/build.gradle.kts`, wired into `check`, running tools in Docker with images pinned by digest, like `verifyProtoContracts`:
1. **Lint:** Redocly CLI `lint` on every OpenAPI file in `contracts/external/` (oasdiff does not lint).
2. **Breaking changes:** for each file, extract the `main` version with `git show main:<path>` into a temp directory and run `oasdiff breaking --fail-on ERR` against it. If the file does not exist on `main` (first PR), the step logs that and skips that file only.
The builder confirms both tools' current CLI flags and licences before pinning.

### Web (`frontend/web`, Angular)
- Standalone Angular app, outside the backend Gradle build (ARCHITECTURE-008), with pinned versions, a committed `package-lock.json`, and `build`, `test` and `e2e` scripts.
- In development the CLI dev server proxies `/api`, `/oauth2`, `/login` and `/logout` to the BFF while keeping the original host (`changeOrigin: false`, BFF honours forwarded headers), so the OIDC redirect URI is the dev-server origin, which is the one registered in the realm.
- Screens:
  - **Create user:** email (required), first and last name (optional). A `registrationId` (`crypto.randomUUID()`) is generated when the form is opened and regenerated whenever a field changes, so a resubmit of the same values is retry-safe and edited values are never silently dropped. On success it navigates to the user page.
  - **User page** `/users/:id`: shows the profile and a Delete button. After deleting, it returns to Create with the deleted user's values pre-filled and a "User deleted" notice, so step 4 is one click (a fresh `registrationId`).
- A `401` from any API call sends the browser to the BFF login.

### Local environment
- Root `compose.yaml` runs PostgreSQL (with `provision.sql` applied on init) and Keycloak, both images pinned by digest (TECHNOLOGY-013). The realm is exported as code with environment placeholders for the client secret and the test user's password: a confidential BFF client, a redirect URI for the Angular dev-server origin, an audience mapper that adds the core, and one test user. Secrets come from a git-ignored `.env`, with a committed `.env.example` (TECHNOLOGY-007).
- Core and BFF run with `bootRun` in the `local` profile; Angular with its dev server. A short README section (or script) lists the steps, ending with the Playwright run.

### Verification
- **Users BC:** unit tests; Testcontainers integration tests for find, delete, deleted-is-hidden, the row surviving a delete with `deleted_at` set (no hard delete), repeated delete, unknown delete, and recreate (same attributes, new id). `theAdapterMapsEveryField` covers `deleted_at`.
- **Core gRPC:** an integration test with real PostgreSQL that serves a test JWKS and uses the production decoder configuration (no stub decoder): a valid call succeeds; missing, expired, wrong-issuer or wrong-audience tokens are rejected; status mapping. A test enumerates every registered gRPC service and calls each without a token, expecting `UNAUTHENTICATED` or no such service (reflection and health off).
- **BFF:** web-layer tests covering: 401 without a session, 403 without a CSRF token, cookie attributes, no token in any response body or header, logout (session and Keycloak), token refresh, status mapping including `UNAUTHENTICATED`→502 and the `409` deleted-retry case, and request/response validation against the OpenAPI file. The core is replaced by an in-process gRPC server, which also asserts that the token is forwarded.
- **Web:** minimal component tests for the registrationId rule and the 401 redirect.
- **End to end:** Playwright in `frontend/web` against the local environment: log in through Keycloak, then the four steps. Run locally; not yet in CI (gap).
- `./backend/gradlew -p backend build` green, including `verifyHttpContracts`.
- Catalog entries, locks and verification metadata updated per `docs/README.md` for: Spring gRPC/grpc-java, protobuf plugin and protoc, Spring Security `oauth2-client` and `oauth2-resource-server`, the OpenAPI validator library used in BFF tests, and the in-process gRPC test support. Verification metadata may cover only the OS classifier of protoc on the machine that wrote it; the builder checks that and records a gap if needed.

### Documentation updates
`backend/bc/users/DOMAIN.md` (soft delete, find), `frontend/web/README.md` (Angular, how to run), `contracts/integration/README.md` (stubs wired), `docs/open-questions.md` (temporary authorization rule, production SPA serving), `docs/implementation-gaps.md` (stubs and gRPC now wired; BFF endpoints exist; local plaintext gRPC; e2e and web build not in CI; session store single-instance).

## Left to the builder
- Exact versions (Spring gRPC, protobuf plugin, Angular, Keycloak, Playwright, Redocly CLI, oasdiff), checked against Boot 4.2.0 and current advisories.
- Class names beyond those stated; how the not-found exception is named.
- Gradle wiring of protobuf code generation, within the constraints above.
- Which OpenAPI validator library the BFF tests use.
- Angular styling and component structure (plain, no UI library unless needed).
