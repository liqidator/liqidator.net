# TECHNOLOGY-016: Persistence strategy for bounded contexts

**Status:** Accepted  
**Date:** 2026-12-15  
**Scope:** Java bounded contexts in the modular monolith  
**Supersedes:** none  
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
- Coding rules: `.claude/rules/persistence.md`.
