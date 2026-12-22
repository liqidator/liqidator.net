# Persistence coding standard

Applies to BC persistence code: ports, adapters, JPA entities, Flyway migrations and their tests.
Decisions: TECHNOLOGY-005, -006, -012, -014, -016; ARCHITECTURE-001, -009. Flyway only, never Liquibase.

## Mandatory
- Domain and application code never use JPA, Hibernate, JDBC or Spring Data (`ArchitectureTest`). Ports never expose JPA entities or other persistence types.
- JPA entities (`<Aggregate>JpaEntity`) and Spring Data repositories (`<Aggregate>JpaRepository`) stay in `..infrastructure.persistence.jpa..`; the port lives in `..domain.repository..` and `<Aggregate>RepositoryAdapter` implements it (ARCHITECTURE-013). Map entities to domain types explicitly in the adapter. No mapper frameworks.
- Adapters translate persistence exceptions into domain or application outcomes. Nothing persistence-specific crosses a port.
- Every `@Transactional` outside a BC's Spring Data repositories names that BC's transaction manager, e.g. `@Transactional(transactionManager = "usersTransactionManager")`. Each BC has its own manager, so an unqualified one fails or binds the wrong BC.
- No network call (gRPC, Keycloak, HTTP) inside a database transaction.
- No transaction spans two BCs (TECHNOLOGY-014). Cross-BC work uses module APIs or events and is retry-safe (ARCHITECTURE-009).
- Business invariants that need atomicity are enforced by database constraints, for example insert-first plus a unique constraint for idempotency. Add a uniqueness constraint only when a business ADR requires it; never infer one from a field name (USERS-002: email is not unique).
- Read-modify-write aggregates carry `@Version` (TECHNOLOGY-016 point 11). A bulk update of a versioned entity checks or increments the version itself.
- Bind parameters only. Never build SQL or JPQL by concatenating input.
- Enums use `@Enumerated(EnumType.STRING)`, never `ORDINAL`.
- Time is stored as `Instant` in `timestamptz`, taken from the injected `Clock`.
- Flyway owns the schema. Hibernate only validates it (`hbm2ddl.auto=validate`). Migrations follow TECHNOLOGY-006 and are never edited after they are applied.
- JPA mappings match the migrations: column lengths, nullability and constraints agree with the domain's validation.
- Persistence tests run against PostgreSQL with Testcontainers, provisioned like production (`provision.sql`, the BC role). Never H2. They cover the adapter, the migrations, the constraints, and each concurrency or idempotency path.
- Never log personal data or SQL parameter values.

## Preferred
- Queries, in this order: derived methods, JPQL `@Query`, Specifications or Criteria (only for filters that really vary at runtime), Hibernate HQL, native SQL, JDBC. Native SQL and JDBC need the justification TECHNOLOGY-016 point 6 requires (reason, alternatives, trade-offs) in a comment, and a PostgreSQL test.
- Application-generated UUID ids. With an assigned id, implement `Persistable.isNew` so that a save inserts instead of merging.
- Single-statement operations may keep their transaction in the adapter. A use case with more than one write gets a transaction at the application service.
- Read-only queries use `@Transactional(transactionManager = "<bc>TransactionManager", readOnly = true)` where a transaction is needed.
- List and read screens use DTO or interface projections instead of loading aggregates.
- Lists are paged, with a deterministic order (a unique tie-breaker such as the id). An unpaged list is a marked `shortcut:`.
- Add an index only for a query that needs it, and name that query in the migration.
- Associations are lazy. Load what a use case needs with a fetch join or an entity graph; watch for N+1 queries in tests.
- Lombok rules for entities: `.claude/rules/lombok.md`.

## Needs a human decision (ask first)
- Pessimistic locking, or conflict handling that users see (for example a 409 on a concurrent edit).
- Second-level or query cache.
- Generic soft delete or audit columns. Soft delete is a per-BC business rule today (USERS-004).
- CQRS read models or a separate read database.
- Distributed transactions or XA.
- A schema shared between BCs, or any grant across schemas. Already decided: the insert-only grant on `outbox.outbox_record` (TECHNOLOGY-023).
