# TECHNOLOGY-016: Persistence strategy for bounded contexts

**Status:** Accepted  
**Date:** 2026-12-15  
**Scope:** Java bounded contexts in the modular monolith  
**Supersedes:** none  
**Amended:** 2026-12-27: the rules below, until now only in the agent instructions, are part of this ADR.  
**Amended:** 2026-12-16: point 6 states the query preference order and what portability means; point 11 adds optimistic locking; the outdated migration section is removed.  

## Context
The application uses DDD, hexagonal architecture, Spring Boot and Spring Modulith. Persistence choices must preserve domain independence, maintainability and reasonable database portability. Low-level JDBC and database-specific SQL should not be selected by default.

## Decision
1. Use **Spring Data JPA** as the default for standard aggregate persistence.
2. Use **Hibernate** as the JPA ORM implementation.
3. Use **Flyway** for versioned database schema migrations; do not use Liquibase for new migrations.
4. Define repository ports in the domain/application boundary as appropriate. Ports must not depend on Spring, JPA, Hibernate, JDBC or database-specific types.
5. Implement these ports using persistence adapters. Keep JPA entities and Spring Data repository interfaces inside the infrastructure adapter; map explicitly to domain aggregates where needed.
6. Use the least powerful query mechanism that does the job, in this order of preference: Spring Data derived methods; JPQL (`@Query`); Spring Data Specifications or the Criteria API for filters that vary at runtime; Hibernate-specific HQL; native SQL; JDBC. The order serves readability and correctness, not vendor portability (point 9): JPA-standard code is the default, Hibernate-specific features are acceptable when they avoid native SQL, and PostgreSQL-specific SQL is acceptable when it is justified. Native SQL and JDBC are exceptions that need a documented technical justification, including alternatives, trade-offs and a PostgreSQL test.
7. Schema evolution is owned by Flyway. Hibernate must not automatically modify production schemas; prefer schema validation.
8. Database uniqueness constraints and transactional concurrency guarantees remain mandatory where business invariants require them. JPA alone does not solve atomic idempotency.
9. PostgreSQL remains the only supported database (TECHNOLOGY-005). Portability applies to application code; migrations, `provision.sql` and schema/role isolation may be PostgreSQL-specific (TECHNOLOGY-014).
10. Each BC has its own EntityManagerFactory and transaction manager, matching its own schema and role (TECHNOLOGY-014).
11. An aggregate that is changed by read-modify-write carries a JPA `@Version`, and a conflicting change fails instead of overwriting another one. Insert-only aggregates and changes made by one atomic statement need no version. A bulk update of a versioned entity must check or increment the version itself, because it bypasses Hibernate's check. Pessimistic locking, and conflict handling that users see, need a human decision.

## Rules and responsibilities
**Borders.**
- JPA entities and Spring Data repositories stay in `infrastructure.persistence.jpa`; mapping to domain types is written by hand, without a mapper framework. The adapter translates persistence exceptions into domain or application outcomes.

**Transactions.**
- Each BC has its own transaction manager, so every `@Transactional` names it. An unqualified one fails or binds the wrong BC.
- No network call (gRPC, identity provider, HTTP, mail) inside a database transaction.
- No transaction spans two BCs (TECHNOLOGY-014). Work across BCs uses module APIs or messages and is safe to repeat (ARCHITECTURE-009).
- A use case with more than one write has its transaction at the application service. A single statement may keep it in the adapter. A read-only query that needs a transaction uses `readOnly = true`.

**Mapping and schema.**
- Flyway owns the schema; Hibernate only validates it (`hbm2ddl.auto=validate`). Column lengths, nullability and constraints agree with the domain's validation.
- Enums are stored as `EnumType.STRING`. Time is an `Instant` in `timestamptz`, taken from the injected `Clock`.
- Ids are UUIDs created by the application. An entity with an assigned id implements `Persistable.isNew`, so that saving inserts instead of merging.
- A uniqueness constraint needs a business ADR; it is never inferred from a field name. An index names the query that needs it, in the migration.

**Queries.**
- Parameters are always bound. SQL and JPQL are never built by concatenating input.
- Lists are paged, in a deterministic order with a unique last criterion such as the id. A list without paging is a marked shortcut.
- Associations are lazy; a use case loads what it needs with a fetch join or an entity graph. Read screens use projections.

**Privacy.** Personal data and SQL parameter values are never logged.

**Tests** run against PostgreSQL in a container, provisioned like production with the role of the BC, never against another database.

**Needs a human decision:** second-level or query cache; generic soft delete or audit columns; read models or a separate read database; distributed transactions; a schema shared between BCs or any grant across schemas (one exists: TECHNOLOGY-023).

## Consequences
- Domain logic remains independent of persistence technology.
- Common persistence operations require less handwritten SQL.
- Explicit mapping can introduce boilerplate and performance overhead.
- JPA does not guarantee SQL/database portability for every feature.
- Specialized SQL may still be necessary for concurrency, bulk operations or performance.

## Verification
- Architecture tests prevent the domain and application packages of each BC from importing persistence frameworks (the BC module also contains its persistence adapters).
- Integration tests cover repository adapters, migrations, transactions and concurrency/idempotency.
- A test proves that a concurrent change of each versioned aggregate is rejected.
- Any exception to the default must reference a documented decision or approved technical justification.
