# Shared projects and Idempotency-Key Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Creating a user is safe to repeat through an `Idempotency-Key` header instead of the body field `registrationId`, using a reusable starter in the new `backend/shared` area.

**Architecture:** `users-v1` moves to `backend/shared/contracts`. A new starter stores the key in the BC's own schema, in the same transaction as the business change. The BFF validates and forwards the key; Users is the first BC to use the starter.

**Tech Stack:** Java 25, Spring Boot 4.2.0, PostgreSQL 18, Flyway, gRPC/protobuf, Angular, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-12-22-reliability-design.md`, phases 1 and 2 (Sections 5, 6, 7, 12, 17, 18). Rules: ARCHITECTURE-014, -015, -016.

## Global Constraints

- Gradle paths `:shared:contracts:<name>`, `:shared:libs:<name>`; library package `net.liqidator.app.shared.<topic>`, auto-configuration in `.autoconfigure`.
- No component scan, `@EntityScan` or `@EnableJpaRepositories` in a starter. No BC name or type in a library.
- Properties under `liqidator.reliability.idempotency.*`: `enabled` = `true`, `wait-limit` = `2s`. Every property is documented in the record's Javadoc.
- Header name `Idempotency-Key`, protobuf field `idempotency_key`. Key: UUID. Fingerprint: SHA-256.
- Error codes: `idempotencyKeyMissing`, `idempotencyKeyInvalid` (400, in `errors`); `idempotencyKeyReused` (422); `requestInProgress`, `userDeleted` (409).
- Never log or echo email, names or the key's fingerprint input.
- Run git and Gradle inside WSL. Before each commit: `./backend/gradlew -p backend format`.
- New dependencies: follow "Changing dependencies" in `docs/README.md` (lock files and `verification-metadata.xml`).

## Two pull requests, both against `main`

| Pull request | Branch | Tasks |
|---|---|---|
| 1 | `feature/shared-projects` | 1 |
| 2, after 1 is merged | `feature/idempotency-key` | 2 to 7 |

Pull request 2 is not split: a starter arrives with its first use (ARCHITECTURE-015), and core, BFF and web app change together.

## Difference from the design

Section 7 describes expiring keys: `expires_at`, the property `retention`, `Expiry` and a cleanup job. The only operation in this plan is registration, whose keys never expire, so that code would run for nobody. **It is left out until the first operation whose keys expire.** A nullable `expires_at` can be added then without touching existing rows. `execute` also takes and returns the stored result as a `String` instead of a generic type, because the only result is an id.

## Review Focus

1. A token without `sub`: two people must never share the caller `null`; the call is refused (Task 4).
2. A slow first request: the second one gets 409 after about 2 s and does not hold its connection until the BFF's deadline (Task 2).
3. The first request fails after its key was inserted: the same key works afterwards (Task 2).
4. The same data typed with extra spaces is the same request, not a 422 (Task 3).
5. An empty name and a missing name are the same request (Task 4).

---

### Task 1: Move the contract project to `backend/shared`

**Files:**
- Move: `backend/contracts/users-v1/` to `backend/shared/contracts/users-v1/`; `backend/contracts/gradle.lockfile` to `backend/shared/contracts/gradle.lockfile`
- Modify: `backend/settings.gradle.kts`, `backend/build.gradle.kts`, the `build.gradle.kts` of `bc/users`, `bff/gateway`, `apps/core-app`, `apps/bff-app`
- Modify: `contracts/integration/README.md`, `docs/implementation-gaps.md`

**Interfaces:**
- Produces: project `:shared:contracts:users-v1`; edge and package rules for `:shared:libs:*`.

- [ ] **Step 1:** Move with `git mv`, replace `:contracts:users-v1` by `:shared:contracts:users-v1` everywhere in `backend/**/*.kts`, and fix the comment on the protobuf plugin. Generated Java packages stay unchanged.
- [ ] **Step 2:** Replace `edgeAllowed` in `backend/build.gradle.kts`:

```kotlin
// ARCHITECTURE-015: the BFF has no database, so it may not use the starters that need one.
val databaseStarters = setOf(":shared:libs:liqidator-outbox-spring-boot-starter", ":shared:libs:liqidator-idempotency-spring-boot-starter")
fun isBff(project: String) = project.startsWith(":bff:") || project == ":apps:bff-app"
fun edgeAllowed(from: String, to: String) = when {
    to == ":platform" -> true                                            // TECHNOLOGY-002
    to.startsWith(":apps:") -> false                                     // deployables are never libraries
    from.startsWith(":shared:contracts:") -> false                       // ARCHITECTURE-015
    from.startsWith(":shared:libs:") -> to.startsWith(":shared:libs:")   // ARCHITECTURE-015
    isBff(from) && to in databaseStarters -> false                       // ARCHITECTURE-015
    to.startsWith(":shared:") -> from.startsWith(":bc:") || isBff(from) || from == ":apps:core-app"
    from.startsWith(":bc:") -> to.startsWith(":bc:") && (from to to) !in forbiddenBcEdges // ARCHITECTURE-006
    isBff(from) -> to.startsWith(":bff:")                                // ARCHITECTURE-006
    from == ":apps:core-app" -> to.startsWith(":bc:")                    // ARCHITECTURE-007
    else -> false                                                        // new project kinds need a rule first
}
```
  `edgeAdr` returns `ARCHITECTURE-015` when either side starts with `:shared:`.
- [ ] **Step 3:** In `packageAllowed`, add: `:shared:libs:liqidator-<topic>-spring-boot-starter` may hold sources only under `net/liqidator/app/shared/<topic>/`.
- [ ] **Step 4:** Re-lock: `./backend/gradlew -p backend resolveAndLockAll --write-locks`. Expected: a new empty lock file for `:shared`, moved ones otherwise unchanged.
- [ ] **Step 5:** Prove that the rules reject. Add `implementation(project(":bc:identity"))` to `users-v1`, run `./backend/gradlew -p backend verifyProjectGraph`. Expected: FAIL naming `:shared:contracts:users-v1 -> :bc:identity (ARCHITECTURE-015)`. Revert.
- [ ] **Step 6:** Update the path in `contracts/integration/README.md`. In `docs/implementation-gaps.md` update the two bullets that name `:contracts:*`, and drop "`backend/shared` does not exist yet".
- [ ] **Step 7:** Run `./backend/gradlew -p backend build`. Expected: BUILD SUCCESSFUL. `grep -rn '":contracts:' backend --include=*.kts` finds nothing.
- [ ] **Step 8:** Commit: `refactor(build): move contract projects to backend/shared`

---

### Task 2: Idempotency starter

**Files** (below `backend/shared/libs/liqidator-idempotency-spring-boot-starter/`):
- Create: `build.gradle.kts`; include the project in `backend/settings.gradle.kts`
- Create in `src/main/java/net/liqidator/app/shared/idempotency/`: `IdempotentOperations`, `IdempotentRequest`, `Fingerprint`, `IdempotencyKeyReusedException`, `RequestInProgressException`, `IdempotentOperationsFactory`, `JdbcIdempotentOperations` (package-private)
- Create in `.../idempotency/autoconfigure/`: `IdempotencyAutoConfiguration`, `IdempotencyProperties`
- Create: `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`, `src/main/resources/META-INF/liqidator/idempotency_key.sql` (template)
- Test: `FingerprintTest`, `JdbcIdempotentOperationsTest`, `autoconfigure/IdempotencyAutoConfigurationTest`

**Interfaces:**
- Produces:

```java
public interface IdempotentOperations {
    String execute(IdempotentRequest request, Supplier<String> operation);
}
public record IdempotentRequest(String caller, String operation, UUID key, String fingerprint) {} // no component may be null
public final class Fingerprint { public static String of(String... values) }                      // 64 lower-case hex characters
public final class IdempotentOperationsFactory {
    public IdempotentOperationsFactory(boolean enabled, Duration waitLimit, Clock clock)
    public IdempotentOperations create(String schema, DataSource dataSource, PlatformTransactionManager transactions)
}
record IdempotencyProperties(@DefaultValue("true") boolean enabled, @DefaultValue("2s") @DurationMin(millis = 1) Duration waitLimit)
```

- [ ] **Step 1:** Build file: `implementation` of `spring.boot.starter`, `spring.boot.validation`, `spring.jdbc`; configuration processor and non-incremental `compileJava` exactly as in `bff/gateway/build.gradle.kts`; tests with `spring.boot.test`, `testcontainers.postgresql`, runtime `postgresql` and `junit.launcher`.
- [ ] **Step 2:** Template:

```sql
CREATE TABLE idempotency_key (
    caller      varchar(512) NOT NULL,
    operation   varchar(100) NOT NULL,
    key         uuid         NOT NULL,
    fingerprint char(64)     NOT NULL,
    result      text,
    created_at  timestamptz  NOT NULL,
    PRIMARY KEY (caller, operation, key)
);
```
- [ ] **Step 3:** Write `FingerprintTest`:

```java
assertThat(Fingerprint.of("ab", "c")).isNotEqualTo(Fingerprint.of("a", "bc"));
assertThat(Fingerprint.of("a", null)).isNotEqualTo(Fingerprint.of("a", ""));
assertThat(Fingerprint.of("a", "b")).isEqualTo(Fingerprint.of("a", "b")).matches("[0-9a-f]{64}");
```
- [ ] **Step 4:** Write `JdbcIdempotentOperationsTest` against PostgreSQL (same image digest as `UsersDatabaseTest`), with schema `sample` built from the template plus `sample.thing(name text)`. The operation inserts a `thing` and returns a new UUID string. Wait limit 500 ms. Tests and what each asserts:
  - `repeatedRequestReturnsTheFirstResult`: same result twice, one `thing`.
  - `concurrentRequestsRunTheOperationOnce`: 20 virtual threads, one distinct result, one `thing`.
  - `aDifferentFingerprintIsRejected`: `IdempotencyKeyReusedException`, one `thing`.
  - `anotherCallerOrOperationIsAnotherRequest`: three `thing`s for the same key.
  - `aFailedOperationLeavesNothing`: the operation inserts and then throws; no `thing`, no key row; the same key then succeeds.
  - `aLostConnectionLeavesNothing`: the operation inserts, then an administrator connection calls `pg_terminate_backend` on its session; no rows; the same key then succeeds.
  - `aRunningFirstRequestEndsTheWait`: the first operation blocks on a latch; the second call throws `RequestInProgressException` after at least 500 ms and less than 2 s; after the latch opens, repeating it returns the first result.
  - `theWaitLimitDoesNotReachTheOperation`: inside the operation, `current_setting('lock_timeout')` is `0`.
  - `aMissingTableFailsOnCreate`: `create("missing", ...)` throws `IllegalStateException` whose message contains `missing.idempotency_key`.
  - `aSchemaNameIsNotSql`: `create("a;b", ...)` throws `IllegalArgumentException`.
- [ ] **Step 5:** Run `./backend/gradlew -p backend :shared:libs:liqidator-idempotency-spring-boot-starter:test`. Expected: FAIL, classes missing.
- [ ] **Step 6:** Implement. `Fingerprint` hashes, per value, its UTF-8 byte length, a colon and the bytes; `-1:` for null. `JdbcIdempotentOperations.execute` runs in a `TransactionTemplate` (propagation `REQUIRED`) with a `JdbcClient` on the same data source:

```
previous = SELECT current_setting('lock_timeout')
SELECT set_config('lock_timeout', '<waitLimit in ms>ms', true)
inserted = INSERT INTO <schema>.idempotency_key (caller, operation, key, fingerprint, created_at) VALUES (...) ON CONFLICT DO NOTHING
           -- SQLSTATE 55P03 in the cause chain: throw RequestInProgressException
SELECT set_config('lock_timeout', previous, true)
inserted = 1: result = operation.get() (not null); UPDATE ... SET result; return result
inserted = 0: SELECT fingerprint, result; different: throw IdempotencyKeyReusedException; else return result
```
  The comment on the insert gives the justification TECHNOLOGY-016 point 6 asks for (text in ARCHITECTURE-016). `create` accepts only schema names matching `[a-z_][a-z0-9_]*`, and with one query checks that the table exists and that the role has `SELECT`, `INSERT` and `UPDATE` on it. `created_at` comes from the application's `Clock` bean. Exception messages contain the operation name, never caller or key.
- [ ] **Step 7:** Run the tests again. Expected: PASS.
- [ ] **Step 8:** Write `IdempotencyAutoConfigurationTest` with `ApplicationContextRunner`: a factory bean exists by default; an application's own factory replaces it; with `enabled=false` the context starts but `create` throws `IllegalStateException` naming `liqidator.reliability.idempotency.enabled`; `wait-limit=0s` fails the startup (PostgreSQL reads 0 as "no limit"). Run: FAIL. Implement the auto-configuration and the imports file. Run: PASS.
- [ ] **Step 9:** Prove the BFF rule: add the starter to `bff/gateway`, run `verifyProjectGraph`. Expected: FAIL naming ARCHITECTURE-015. Revert.
- [ ] **Step 10:** Re-lock and commit: `feat(shared): add idempotency starter`

---

### Task 3: Users stores the key

**Files:**
- Create: `backend/bc/users/src/main/resources/db/migration/users/V3__create_idempotency_key.sql`
- Modify in `bc/users`: `UsersFacade`, `DefaultUsersFacade`, `UserRepository`, `UserRepositoryAdapter`, `UserJpaRepository`, `UserJpaEntity`, `UsersGrpcService`, `build.gradle.kts`, `DOMAIN.md`
- Modify in `apps/core-app`: `UsersPersistenceConfiguration`, `application.yml`, `build.gradle.kts`
- Test: `UserRegistrationTest`, `UserDeletionTest`

**Interfaces:**
- Consumes: Task 2.
- Produces: `UUID UsersFacade.register(String caller, UUID idempotencyKey, String email, String firstName, String lastName)`; it throws the starter's two exceptions. `void UserRepository.insert(User user)` replaces `insertOrFind`.

- [ ] **Step 1:** Change the tests. All existing `register(id, ...)` calls become `register("test", id, ...)`. Replace `aRetryReturnsTheFirstUserUnchanged` and add:

```java
@Test
void aRepeatedRegistrationReturnsTheFirstUser() {
    var key = UUID.randomUUID();
    var first = users.register("test", key, "retry@example.com", "First", null);
    assertThat(users.register("test", key, " retry@example.com ", "First ", "")).isEqualTo(first);
    assertThat(countByEmail("retry@example.com")).isOne();
}

@Test
void theSameKeyWithOtherDataIsRejected() {
    var key = UUID.randomUUID();
    users.register("test", key, "one@example.com", null, null);
    assertThatThrownBy(() -> users.register("test", key, "two@example.com", null, null))
        .isInstanceOf(IdempotencyKeyReusedException.class);
    assertThat(countByEmail("two@example.com")).isZero();
}

@Test
void anotherCallerWithTheSameKeyCreatesAnotherUser() {
    var key = UUID.randomUUID();
    assertThat(users.register("a", key, "caller@example.com", null, null))
        .isNotEqualTo(users.register("b", key, "caller@example.com", null, null));
}

@Test
void aLateRepetitionStillReturnsTheFirstUser() {
    var key = UUID.randomUUID();
    var first = users.register("test", key, "late@example.com", null, null);
    admin().sql("UPDATE users.idempotency_key SET created_at = now() - interval '5 years' WHERE key = ?").param(key).update();
    assertThat(users.register("test", key, "late@example.com", null, null)).isEqualTo(first);
}
```
  In `theAdapterMapsEveryField` drop the `registration_id` entry; `anIntegrityErrorThatIsNotARetryIsRethrown` becomes `insertingTheSameIdTwiceFails` with `repository.insert(user)` twice. `concurrentRegistrationsCreateOneUser` keeps its assertions.
- [ ] **Step 2:** Run `./backend/gradlew -p backend :apps:core-app:test --tests '*UserRegistrationTest' --tests '*UserDeletionTest'`. Expected: FAIL, does not compile.
- [ ] **Step 3:** Migration V3: the template's `CREATE TABLE`, then `ALTER TABLE app_user ALTER COLUMN registration_id DROP NOT NULL;` with a comment that a later release drops the column.
- [ ] **Step 4:** Persistence: remove `registrationId` from the entity, `findByRegistrationId`, and the **`REQUIRES_NEW` override of `saveAndFlush`**. With it, the user would be committed apart from the key. The adapter's `insert` calls the inherited `saveAndFlush`, which joins the open transaction.
- [ ] **Step 5:** `DefaultUsersFacade.register`: build the `User` first (invalid input is rejected before any key is stored), then `execute` with operation `"users.register"` and `Fingerprint.of(user.email(), user.firstName(), user.lastName())`, so the fingerprint uses the normalized values. Inject `@Qualifier("usersIdempotentOperations") IdempotentOperations`.
- [ ] **Step 6:** `UsersPersistenceConfiguration`: bean `usersIdempotentOperations`, `@DependsOn("usersFlyway")`, calling `factory.create("users", usersDataSource, usersTransactionManager)`. Document `wait-limit` in the core's `application.yml` as a comment, including that it must stay below `liqidator.bff.core.deadline`; add the same note to `CoreCallProperties`.
- [ ] **Step 7:** Keep `UsersGrpcService` compiling: pass caller `"grpc"` and the old `registration_id`. Task 4 replaces both.
- [ ] **Step 8:** Run Step 2's command. Expected: PASS. Run `--tests '*ArchitectureTest' --tests '*ConfigurationMetadataTest'`. Expected: PASS.
- [ ] **Step 9:** Update `DOMAIN.md` and the Javadoc of `register`: repetition, other data under the same key, the wait limit, keys never expire, and a deleted user's id is still returned.
- [ ] **Step 10:** Re-lock and commit: `feat(users): register users with an idempotency key`

---

### Task 4: gRPC contract

**Files:**
- Modify: `contracts/integration/proto/users/v1/users.proto`, `UsersGrpcService`, `backend/bc/users/build.gradle.kts`, `backend/gradle/libs.versions.toml`
- Test: `UsersGrpcTest`

**Interfaces:**
- Consumes: `UsersFacade.register` from Task 3.
- Produces: `CreateUserRequest.idempotency_key = 5`; statuses `ALREADY_EXISTS` (key reused), `ABORTED` (still running), `FAILED_PRECONDITION` (user deleted).

- [ ] **Step 1:** Proto: `string registration_id = 1 [deprecated = true];` and `string idempotency_key = 5;`. The comments state that `registration_id` is ignored, and list the statuses above.
- [ ] **Step 2:** `UsersGrpcTest`: the helper `create` sets `idempotency_key`; the helper `token` takes the subject as a parameter. In `createGetDeleteRoundTrip` the repeated call uses the same data. Add:
  - `theSameKeyWithOtherDataAlreadyExists`: `ALREADY_EXISTS`, and the description contains neither email.
  - `anotherSubjectWithTheSameKeyGetsAnotherUser`: subjects `tester` and `other`, two different ids.
  - `aMissingKeyIsInvalid`: only `registration_id` set, `INVALID_ARGUMENT`.
  - `aTokenWithoutSubjectIsUnauthenticated`: `UNAUTHENTICATED`, and no user stored.
  - `emptyAndMissingNamesAreTheSameRequest`: first call with `last_name` `""`, second without it, same id.
- [ ] **Step 3:** Run `./backend/gradlew -p backend :apps:core-app:test --tests '*UsersGrpcTest'`. Expected: the new tests FAIL.
- [ ] **Step 4:** Add catalog entry `spring-security-oauth2-jose` (version from the Boot BOM) to `bc:users`. In `UsersGrpcService`, the caller is `iss + "|" + sub` of the `Jwt` principal in `SecurityContextHolder`, which Spring gRPC 1.1.2 sets around the service call. A blank `iss` or `sub` gives `UNAUTHENTICATED`. Map the starter's two exceptions in `reply`.
- [ ] **Step 5:** Run Step 3's command. Expected: PASS. Run `./backend/gradlew -p backend verifyProtoContracts`. Expected: PASS without exceptions.
- [ ] **Step 6:** Re-lock and commit: `feat(users): accept idempotency_key over gRPC`

---

### Task 5: HTTP contract and BFF

**Files:**
- Modify: `contracts/external/users-v1.yaml`; create `contracts/external/.oasdiff-err-ignore.txt`
- Modify in `bff/gateway`: `UserManagementPageController`, `UsersClient`, `GrpcErrorMapping`
- Test: `UsersApiTest`, `FakeCore`, `ContractConventionTest` and its fixture `valid.yaml`

**Interfaces:**
- Consumes: gRPC statuses from Task 4.
- Produces: `POST .../userSubmitted` with required header `Idempotency-Key`, body without `registrationId`; `UUID UsersClient.create(UUID idempotencyKey, String email, String firstName, String lastName)`.

- [ ] **Step 1:** Contract: parameter `IdempotencyKey` (`in: header`, required, `type: string`, `format: uuid`) on `userSubmitted`; remove `registrationId` from the request; response `RegistrationDeleted` becomes `UserSubmittedConflict` (codes `userDeleted`, `requestInProgress`); new 422 response `IdempotencyKeyReused`; update the operation's description and the example code in `Problem`.
- [ ] **Step 2:** `ContractConventionTest`: new rule for every parameter named `Idempotency-Key`, also when given by `$ref`: it is only on POST actions, is required, and has format `uuid`. Violation texts: `<where>: Idempotency-Key belongs only on an action`, `<where>: Idempotency-Key must be required`, `<where>: Idempotency-Key must be a uuid`. One test per text, using the fixture.
- [ ] **Step 3:** `FakeCore`: remember fingerprint-relevant fields per key; other data under a known key gives `ALREADY_EXISTS`; the key is read from `idempotency_key`.
- [ ] **Step 4:** `UsersApiTest`: `create(UUID key)` sends the header; `body(...)` loses the registration. Rename the two existing tests to `doubleSubmitWithSameKeyReturnsSameUserId` and `repeatingAfterDeletionIs409WithItsCode` (code `userDeleted`). Add, each validated with `openApi().isValid(SPEC)` unless the request itself breaks the contract:
  - `missingKeyIs400`: `$.errors[0].field` is `Idempotency-Key`, `$.errors[0].code` is `idempotencyKeyMissing`, core not called.
  - `malformedKeyIs400`: code `idempotencyKeyInvalid`, the response does not contain the sent value, core not called.
  - `reusedKeyIs422`: same key, other email, `$.code` is `idempotencyKeyReused`.
  - `requestInProgressIs409`: `CORE.failure = Status.ABORTED`, `$.code` is `requestInProgress`.
  - `registrationIdInTheBodyIs400`.
- [ ] **Step 5:** Run `./backend/gradlew -p backend :apps:bff-app:test`. Expected: the new tests FAIL.
- [ ] **Step 6:** Implement. The controller takes `@RequestHeader("Idempotency-Key") UUID idempotencyKey` as its first parameter. `GrpcErrorMapping` handles `MissingRequestHeaderException` and `MethodArgumentTypeMismatchException`, and maps `ALREADY_EXISTS` and `ABORTED`.
- [ ] **Step 7:** Run Step 5's command. Expected: PASS.
- [ ] **Step 8:** Run `./backend/gradlew -p backend verifyHttpContracts`. Expected: FAIL, listing exactly two kinds of break on `userSubmitted`: the new required header and the removed `registrationId`. Copy only those lines to `.oasdiff-err-ignore.txt`. Run again. Expected: PASS. Any other break is a mistake in the contract.
- [ ] **Step 9:** Commit: `feat(bff)!: require Idempotency-Key when creating a user`

---

### Task 6: Web app

**Files:**
- Modify: `frontend/web/src/app/users/users.api.ts`, `user-create.component.ts`
- Test: `frontend/web/src/app/users/users.spec.ts`

**Interfaces:**
- Consumes: the HTTP contract from Task 5.
- Produces: `userManagementUserSubmitted(request, idempotencyKey: string)`.

- [ ] **Step 1:** Tests: rename to `theKeyStaysTheSameOnResubmitOfUnchangedForm`, `theKeyChangesWhenAFieldChanges`, `aDeletedUserStartsAFreshForm` (code `userDeleted`). Assert on `request.headers.get('Idempotency-Key')`, and that the body has no `registrationId`. Add `aRequestInProgressKeepsTheKey`: after a 409 `requestInProgress`, `c.idempotencyKey` is unchanged and `c.error()` contains `Try again`.
- [ ] **Step 2:** In `frontend/web`, run `npm test -- --watch=false`. Expected: FAIL.
- [ ] **Step 3:** Rename the component's `registrationId` to `idempotencyKey`, send it as a header, remove it from the request type, and react to `userDeleted`. `requestInProgress` uses the existing general error message.
- [ ] **Step 4:** Run the tests and `npm run build`. Expected: both PASS.
- [ ] **Step 5:** Commit: `feat(web): send Idempotency-Key when creating a user`

---

### Task 7: Documentation and full verification

**Files:**
- Modify: `docs/implementation-gaps.md`, `docs/superpowers/specs/2026-12-22-reliability-design.md`

- [ ] **Step 1:** Gaps: idempotency keys are implemented for creating a user; not implemented are expiring keys with `retention` and cleanup, and the starters for messages, outbox and resilience. Two follow-ups: delete `.oasdiff-err-ignore.txt` once the change is on `main`; drop `app_user.registration_id` in a later release.
- [ ] **Step 2:** Design: note in Section 7 that expiry arrives with its first user, and that `execute` works with a `String` result.
- [ ] **Step 3:** `grep -rn 'registrationId\|registration_id\|registrationDeleted' backend contracts frontend/web/src --include=*.java --include=*.ts --include=*.yaml --include=*.proto --include=*.sql`. Expected: only the deprecated proto field and its comment, migrations V1 and V3, and Spring's OAuth2 meaning.
- [ ] **Step 4:** Run the "Changing dependencies" command from `docs/README.md` and review the diff of lock files and checksums, then `./backend/gradlew -p backend build`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5:** Start the local stack (`run.sh`) and run `npm run e2e` in `frontend/web`. Expected: PASS. If the stack cannot run, say so in the pull request.
- [ ] **Step 6:** Commit: `docs: record idempotency keys as implemented`

The pull request states that core and BFF must be deployed together.
