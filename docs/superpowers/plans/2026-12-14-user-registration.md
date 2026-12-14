# User registration (Users BC)

## Outcome
`UsersFacade.register(registrationId, email, firstName, lastName)` stores a user and returns its immutable `userId`. It is the Users public API that Identity calls on first login (BUSINESS/IDENTITY-005). No HTTP or gRPC endpoint, no events, no photo.

## Affected components
- `bc:users`: `User` domain model, use case, JDBC repository, Flyway migration `db/migration/users`.
- `apps:core-app`: datasource and Flyway run for the `users` schema (TECHNOLOGY-006, -014), role/schema provisioning script, integration tests.
- Catalog, lock files, verification metadata: spring-jdbc, HikariCP, PostgreSQL driver, Flyway, Testcontainers.

## Steps
1. Domain model and validation, with unit tests.
2. Migration, repository, use case.
3. Core-app configuration and provisioning script.
4. Integration tests against PostgreSQL.
5. Update dependency locks and `docs/implementation-gaps.md`; full build.

## Acceptance criteria
- `userId` is a generated UUID; email is never a key (USERS-001, -002).
- Email is required; two users may share it (USERS-002).
- No credentials or provider data in Users (USERS-003).
- Repeating or racing a registration with the same `registrationId` yields one user and the same `userId` (retry safety required by IDENTITY-005).
- Invalid input is rejected and nothing is stored.
- The `users` database role cannot read another BC's schema (TECHNOLOGY-014).

## Verification
`./backend/gradlew -p backend build` (needs Docker), including `ArchitectureTest` and the PostgreSQL integration tests.
