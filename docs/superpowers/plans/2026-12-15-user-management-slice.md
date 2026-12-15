# User Management Vertical Slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. In this repository the `develop-feature` skill applies: executing-plans, one `implementation-reviewer` review at the end, then a pull request.

**Goal:** A logged-in user can create, view, soft-delete and recreate a user through Angular → BFF → gRPC → Users BC → PostgreSQL.

**Architecture:** Users BC gains `find` and soft `delete` behind its existing port. `users.proto` grows additively, and `:contracts:users` generates the stubs. The core serves gRPC with JWT validation, and the BFF runs the OIDC login and calls the core with the user's token. An Angular SPA talks only to the BFF.

**Tech Stack:** Java 25, Spring Boot 4.2.0 (built-in gRPC support, Spring Security `oauth2-client` / `oauth2-resource-server`), Spring Data JPA + Hibernate, Flyway, PostgreSQL, Keycloak, buf, Redocly CLI, oasdiff, Angular, Playwright, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-12-15-user-management-slice-design.md`

## Global Constraints
- Branch `feature/user-management-slice` from latest `origin/main`; never work on `main`, never force-push, never merge.
- Never weaken `verifyProjectGraph`, `verifyPackageLayout`, `verifyLocksMatchCatalog`, `verifyProtoContracts`, `ArchitectureTest`, security or existing tests.
- No new subpackage directly under `net.liqidator.app.core`; core-app config goes in the root package.
- No `UserDeleted` event, no hard delete; `deleted_at` only.
- No unauthenticated endpoint or gRPC service; gRPC reflection and health off.
- No token in browser storage or any BFF response.
- Plaintext gRPC and non-Secure cookie only in the `local` profile.
- Every dependency version in `backend/gradle/libs.versions.toml`; re-lock per `docs/README.md` "Changing dependencies".
- Images pinned by digest; secrets only in git-ignored `.env`.
- Run git and Gradle inside WSL.
- Every temporary rule is marked `shortcut: <limit>, <when to upgrade>`.

## Review Focus
1. Double-clicking Create sends the same `registrationId` twice, and exactly one user results (Task 7 test).
2. An expired access token mid-session is refreshed transparently; a failed refresh gives `401`, the SPA logs in again, and there is no loop (Task 5 test).
3. Opening `/users/<not-a-uuid>` gives `400` from the BFF and a "not found" page in the SPA, never `500` (Task 5 and Task 7 tests).
4. Deleting the same user from two tabs gives `204` in both (Task 1 and Task 5 tests).
5. An email with surrounding spaces is shown as stored (stripped), not as typed (Task 1 test through `find`).

---

### Task 0: Gate and dependency check

**Files:** none changed except the catalog and locks if the check passes.

- [ ] **Step 1:** Confirm on `origin/main`: `feature/users-jpa` merged; USERS-004 amendment, Angular ADR, Spring gRPC + Spring Security ADR, temporary authorization rule, TECHNOLOGY-016 accepted. If any is missing: **stop and ask the human.**
- [ ] **Step 2:** Create branch `feature/user-management-slice` from `origin/main`.
- [ ] **Step 3:** Confirm that the Boot 4.2.0 BOM manages the gRPC server/client starters, `spring-boot-starter-security`, `oauth2-client` and `oauth2-resource-server`. Do this by adding them to the catalog and resolving. Confirm the current CLI flags of Redocly CLI `lint` and `oasdiff breaking --fail-on ERR`. If a starter is not in the BOM: **stop and ask** (the human ruled out plain grpc-java by choice).

### Task 1: Users BC: find and soft delete

**Files:**
- Create: `backend/bc/users/src/main/resources/db/migration/users/V2__add_user_deleted_at.sql`
- Create: `backend/bc/users/src/main/java/net/liqidator/app/core/users/UserProfile.java`, `UserNotFoundException.java`
- Modify: `UsersFacade.java`, `internal/application/DefaultUsersFacade.java`, `internal/application/UserRepository.java`, `internal/persistence/UserEntity.java`, `UserJpaRepository.java`, `JpaUserRepository.java`, `backend/bc/users/DOMAIN.md`
- Create: `backend/apps/core-app/src/main/java/net/liqidator/app/core/ClockConfiguration.java`
- Test: `backend/apps/core-app/src/test/java/net/liqidator/app/core/UserRegistrationTest.java` (extend), new `UserDeletionTest.java` beside it

**Interfaces (produces):**
- `record UserProfile(UUID userId, String email, String firstName, String lastName)`
- `class UserNotFoundException extends RuntimeException` (message holds the id only, no personal data)
- `UsersFacade.find(UUID userId): Optional<UserProfile>`: empty when unknown or deleted
- `UsersFacade.delete(UUID userId): void`: idempotent; throws `UserNotFoundException` for an unknown id
- Port: `Optional<User> findActive(UUID id)`, `boolean markDeleted(UUID id, Instant at)` (true = row exists, now deleted; keeps the first `deleted_at`, e.g. JPQL `coalesce`)
- `@Bean Clock clock()` returning `Clock.systemUTC()`; `@Transactional("usersTransactionManager")` on adapter write methods

- [ ] **Step 1: Write failing tests in `UserDeletionTest`:**
  - `findReturnsTheStoredProfile`: register `" ada@example.com "` → `find` gives email `"ada@example.com"`.
  - `deleteHidesTheUserButKeepsTheRow`: after `delete`, `find` is empty and the row has non-null `deleted_at`.
  - `deletingTwiceSucceedsAndKeepsTheFirstTimestamp`
  - `deletingAnUnknownUserThrowsUserNotFound`
  - `recreatingWithTheSameAttributesGivesANewId`: same email and names, new `registrationId` → different id, and `find` returns it.
  - Extend `theAdapterMapsEveryField` to assert that `deleted_at` is null on insert.
- [ ] **Step 2:** Run `./backend/gradlew -p backend :apps:core-app:test --tests '*UserDeletionTest' --tests '*UserRegistrationTest'`. Expected: compile FAIL.
- [ ] **Step 3:** Implement the migration (`ALTER TABLE app_user ADD COLUMN deleted_at timestamptz;`), the entity field, the port, the adapter, the facade and the `Clock` bean.
- [ ] **Step 4:** Rerun the same command. Expected: PASS. Then run `:apps:core-app:test --tests '*ArchitectureTest'`. Expected: PASS.
- [ ] **Step 5:** Update `DOMAIN.md` (soft delete, find), then commit: "Add find and soft delete to the Users BC".

### Task 2: Contract and generated stubs

**Files:**
- Modify: `contracts/integration/proto/users/v1/users.proto`, `contracts/integration/README.md`, `backend/settings.gradle.kts`, `backend/gradle/libs.versions.toml`, lock files, `backend/gradle/verification-metadata.xml`
- Create: `backend/contracts/users/build.gradle.kts` (projectDir under `backend/`; proto srcDir `../../../contracts/integration/proto`)

**Interfaces (produces):** Java package `net.liqidator.app.contracts.users.v1`, containing `UsersServiceGrpc` and the messages below.

- [ ] **Step 1:** Edit the proto, additively only:
  - `GetUserResponse.first_name = 3`, `last_name = 4`
  - `CreateUser(CreateUserRequest{registration_id=1, email=2, first_name=3, last_name=4}) returns (CreateUserResponse{user_id=1})`
  - `DeleteUser(DeleteUserRequest{user_id=1}) returns (DeleteUserResponse{})`
  - Comment: `CreateUser` returns `FAILED_PRECONDITION` when the registration's user has been deleted.
- [ ] **Step 2:** Add `:contracts:users` with protobuf codegen; take the protoc and grpc plugin versions from the catalog. Re-lock with the empty-Gradle-home command.
- [ ] **Step 3:** Run `./backend/gradlew -p backend build`. Expected: PASS, including `verifyProtoContracts` (buf lint + breaking against `main`) and `verifyProjectGraph`. Check whether the protoc verification metadata covers other OS classifiers; if not, add a line to `docs/implementation-gaps.md`.
- [ ] **Step 4:** Update the README ("stubs wired") and commit: "Generate Users gRPC stubs".

### Task 3: Core gRPC service with token validation

**Files:**
- Create: `backend/bc/users/src/main/java/net/liqidator/app/core/users/internal/grpc/UsersGrpcService.java`
- Modify: `backend/bc/users/build.gradle.kts` (adds `:contracts:users` and the gRPC server dependency)
- Create: `backend/apps/core-app/src/main/java/net/liqidator/app/core/GrpcSecurityConfiguration.java`
- Create: `backend/apps/core-app/src/main/resources/application.yml` (issuer URI, audience, reflection and health off) and `application-local.yml` (plaintext)
- Test: `backend/apps/core-app/src/test/java/net/liqidator/app/core/UsersGrpcTest.java`

**Interfaces:**
- Consumes: `UsersFacade.register/find/delete`, `UserNotFoundException` (Task 1), stubs (Task 2).
- Produces: gRPC `UsersService` on the core. It requires metadata `authorization: Bearer <access token>`, with audience `liqidator-core`.

- [ ] **Step 1: Write failing tests:**
  - The test serves a JWKS from an in-test HTTP server and signs tokens with its key. It uses the production decoder configuration (issuer, audience, expiry validators), not a stub.
  - `createGetDeleteRoundTrip`
  - `getOfDeletedUserIsNotFound`
  - `deleteTwiceIsOk`
  - `deleteUnknownIsNotFound`
  - `invalidEmailIsInvalidArgument`
  - `malformedUserIdIsInvalidArgument`
  - `retryOfDeletedRegistrationIsFailedPrecondition`
  - `missingExpiredWrongIssuerOrWrongAudienceTokenIsUnauthenticated`
  - `everyRegisteredServiceRejectsCallsWithoutToken`: enumerate the server's services, call each without a token, expect `UNAUTHENTICATED` or `UNIMPLEMENTED`; assert that reflection and health are absent.
- [ ] **Step 2:** Run `./backend/gradlew -p backend :apps:core-app:test --tests '*UsersGrpcTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement the adapter, mapping only to and from `UsersFacade`. `CreateUser`: register, then `find`; if `find` is empty, return `FAILED_PRECONDITION`. Implement the security config: JWT resource server on gRPC, any authenticated principal allowed, marked `// shortcut: any authenticated user may manage users, replace with an Authorization BC check`.
- [ ] **Step 4:** Rerun the test, then `:apps:core-app:test`. Expected: PASS, including `ArchitectureTest`.
- [ ] **Step 5:** Commit: "Serve the Users gRPC API with token validation".

### Task 4: Public HTTP contract and `verifyHttpContracts`

**Files:**
- Create: `contracts/external/users-v1.yaml`
- Modify: `backend/build.gradle.kts` (adds task `verifyHttpContracts`, with `check` depending on it), `contracts/external/README.md`

**Interfaces (produces):** OpenAPI 3.1 file. Endpoints and status codes exactly as the spec's BFF section, plus:
- `400` for a malformed `userId`
- `409` for `POST` when the registration's user was deleted
- Problem Details bodies

- [ ] **Step 1:** Write the OpenAPI file.
- [ ] **Step 2:** Add `verifyHttpContracts`, modelled on `verifyProtoContracts`:
  - Redocly `lint` over `contracts/external/*.yaml`.
  - For each file, `git show main:<path>` into a temp dir, then `oasdiff breaking --fail-on ERR`.
  - Skip a file only when it is absent on `main`, and log `"<path> not on main, breaking check skipped"`.
  - Images pinned by digest.
- [ ] **Step 3:** Run `./backend/gradlew -p backend verifyHttpContracts`. Expected: lint PASS, skip message for `users-v1.yaml`.
- [ ] **Step 4:** Negative check, not committed: introduce a lint error and confirm the task FAILS; revert it.
- [ ] **Step 5:** Commit: "Add the Users HTTP contract and its build check".

### Task 5: BFF login, endpoints and gRPC client

**Files:**
- Modify: `backend/bff/gateway/build.gradle.kts` (adds `:contracts:users`, webmvc, security, `oauth2-client`, gRPC client), `backend/apps/bff-app/src/main/resources/application.yml`
- Create: `application-local.yml`
- Create under `backend/bff/gateway/src/main/java/net/liqidator/app/bff/gateway/`:
  - `security/WebSecurityConfiguration.java` (login, 401 entry point for `/api/**`, CSRF cookie, cookie attributes, RP-initiated logout)
  - `users/UsersController.java`
  - `users/UsersClient.java` (gRPC calls with token and deadline)
  - `users/GrpcErrorMapping.java`
- Test: `backend/bff/gateway/src/test/java/net/liqidator/app/bff/gateway/users/UsersApiTest.java`

**Interfaces:**
- Consumes: the gRPC `UsersService` contract (Task 2) and `contracts/external/users-v1.yaml` (Task 4).
- Produces: `/api/v1/users` endpoints, `/oauth2/authorization/keycloak`, `/login/oauth2/code/keycloak`, `POST /logout`.

- [ ] **Step 1: Write failing tests.** Use MockMvc with an in-process gRPC server that fakes the core and records the metadata. Validate every request and response against `users-v1.yaml` with an OpenAPI validator library chosen in the catalog.
  - `apiWithoutSessionIs401NotRedirect`
  - `postWithoutCsrfIs403`
  - `createForwardsBearerTokenAndReturns201WithLocation`
  - `doubleSubmitWithSameRegistrationIdReturnsSameUserId`
  - `getMapsNotFoundTo404`
  - `malformedUserIdIs400`
  - `deleteTwiceIs204`
  - `deletedRegistrationRetryIs409`
  - `coreUnauthenticatedWithLiveSessionIs502`
  - `deadlineExceededIs504`
  - `expiredAccessTokenIsRefreshedBeforeTheCall`
  - `failedRefreshIs401`
  - `sessionCookieIsHttpOnlySecureSameSiteLax` (default profile)
  - `noTokenInAnyResponseBodyOrHeader`
  - `logoutEndsSessionAndRedirectsToKeycloakEndSession`
- [ ] **Step 2:** Run `./backend/gradlew -p backend :bff:gateway:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. Use the authorized-client manager for refresh. Error mapping:
  - `INVALID_ARGUMENT`→400
  - `NOT_FOUND`→404
  - `FAILED_PRECONDITION`→409
  - `DEADLINE_EXCEEDED`→504
  - `UNAUTHENTICATED`→502
  - other→502
  - Deadline: 5 s.
- [ ] **Step 4:** Run `./backend/gradlew -p backend build`. Expected: PASS (`verifyProjectGraph` must confirm no BFF→BC edge).
- [ ] **Step 5:** Re-lock if not done yet, then commit: "Add BFF login and Users endpoints".

### Task 6: Local environment

**Files:**
- Create: `compose.yaml`, `.env.example`, `infra/keycloak/realm-liqidator.json`
- Modify: `.gitignore` (`.env`), root `README.md` ("Run locally")

- [ ] **Step 1:** Write the compose file:
  - PostgreSQL pinned by digest, with `provision.sql` mounted as an init script and the `users` password set from `.env`.
  - Keycloak pinned by digest, importing the realm.
  - The realm defines confidential client `liqidator-bff` with redirect `http://localhost:4200/login/oauth2/code/keycloak` and post-logout redirect `http://localhost:4200/`, an audience mapper adding `liqidator-core`, and test user `tester`. The secret and password come from `${env.*}` placeholders.
- [ ] **Step 2:** Run `docker compose up -d --wait`. Expected: healthy. Fetching `http://localhost:8180/realms/liqidator/.well-known/openid-configuration` returns 200.
- [ ] **Step 3:** Start core and BFF with `bootRun --args='--spring.profiles.active=local'`. Expected: both start, and Flyway applies V2.
- [ ] **Step 4:** Commit: "Add the local environment for the Users slice".

### Task 7: Angular web app

**Files:** under `frontend/web/`:
- `package.json`, `package-lock.json`, `angular.json`, `proxy.conf.json` (`/api`, `/oauth2`, `/login`, `/logout` → `http://localhost:8080`, `changeOrigin: false`)
- `src/app/users/user-create.component.ts`
- `src/app/users/user-detail.component.ts`
- `src/app/users/users.api.ts`
- `src/app/auth.interceptor.ts` (401 → `location.href = '/oauth2/authorization/keycloak'`)
- `README.md`
- BFF `application-local.yml` gains `server.forward-headers-strategy: framework`.

**Interfaces:** consumes `users-v1.yaml` (hand-written types matching it).

- [ ] **Step 1: Write failing component tests:**
  - `registrationIdStaysTheSameOnResubmitOfUnchangedForm`
  - `registrationIdChangesWhenAFieldChanges`
  - `conflictStartsAFreshForm`
  - `detailOfMissingOrMalformedIdShowsNotFound`
  - `deleteReturnsToCreateWithValuesPrefilledAndNotice`
  - `unauthorizedRedirectsToLogin`
- [ ] **Step 2:** Run `npm test -- --watch=false`. Expected: FAIL.
- [ ] **Step 3:** Implement the two routes (`/` create, `/users/:id` detail) with plain styling.
- [ ] **Step 4:** Run `npm test -- --watch=false` and `npm run build`. Expected: PASS.
- [ ] **Step 5:** Commit: "Add the Angular user management screens".

### Task 8: End-to-end test and documentation

**Files:**
- Create: `frontend/web/e2e/user-lifecycle.spec.ts`, `frontend/web/playwright.config.ts`
- Modify: `docs/open-questions.md`, `docs/implementation-gaps.md`, `frontend/web/README.md`

- [ ] **Step 1:** Write `user-lifecycle.spec.ts`:
  1. Log in as `tester` through the Keycloak page.
  2. Create `ada@example.com` / Ada / Lovelace and remember the id from the URL.
  3. Assert the detail page shows the three values.
  4. Delete, and assert the notice and the pre-filled form.
  5. Submit, and assert a new URL id ≠ the first and the same three values.
  6. Open the first id's URL and assert "not found".
- [ ] **Step 2:** With Task 6's environment and `npm start` running, run `npm run e2e`. Expected: PASS.
- [ ] **Step 3:** Update the docs per the spec's "Documentation updates" section.
- [ ] **Step 4:** Run `./backend/gradlew -p backend build`, `npm test -- --watch=false` and `npm run e2e`. Expected: all PASS; record the outputs for the review.
- [ ] **Step 5:** Commit: "Add the end-to-end test and update docs". Then continue with `develop-feature` phase E (one `implementation-reviewer` review) and the pull request.
