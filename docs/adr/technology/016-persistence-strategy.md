# TECHNOLOGY-016: Persistence strategy for bounded contexts

**Status:** Accepted  
**Date:** 2026-12-15  
**Scope:** Java bounded contexts in the modular monolith  
**Supersedes:** none  

## Context
The application uses DDD, hexagonal architecture, Spring Boot and Spring Modulith. Persistence choices must preserve domain independence, maintainability and reasonable database portability. Low-level JDBC and database-specific SQL should not be selected by default.

## Decision
1. Use **Spring Data JPA** as the default for standard aggregate persistence.
2. Use **Hibernate** as the JPA ORM implementation.
3. Use **Flyway** for versioned database schema migrations; do not use Liquibase for new migrations.
4. Define repository ports in the domain/application boundary as appropriate. Ports must not depend on Spring, JPA, Hibernate, JDBC or database-specific types.
5. Implement these ports using persistence adapters. Keep JPA entities and Spring Data repository interfaces inside the infrastructure adapter; map explicitly to domain aggregates where needed.
6. Prefer standard, high-level, portable APIs. JDBC, native SQL and vendor-specific optimizations are exceptions requiring a documented technical justification, including alternatives, trade-offs and tests.
7. Schema evolution is owned by Flyway. Hibernate must not automatically modify production schemas; prefer schema validation.
8. Database uniqueness constraints and transactional concurrency guarantees remain mandatory where business invariants require them. JPA alone does not solve atomic idempotency.
9. PostgreSQL remains the only supported database (TECHNOLOGY-005). Portability applies to application code; migrations, `provision.sql` and schema/role isolation may be PostgreSQL-specific (TECHNOLOGY-014).
10. Each BC has its own EntityManagerFactory and transaction manager, matching its own schema and role (TECHNOLOGY-014).

## Consequences
- Domain logic remains independent of persistence technology.
- Common persistence operations require less handwritten SQL.
- Explicit mapping can introduce boilerplate and performance overhead.
- JPA does not guarantee SQL/database portability for every feature.
- Specialized SQL may still be necessary for concurrency, bulk operations or performance.

## Verification
- Architecture tests prevent the domain and application packages of each BC from importing persistence frameworks (the BC module also contains its persistence adapters).
- Integration tests cover repository adapters, migrations, transactions and concurrency/idempotency.
- Any exception to the default must reference a documented decision or approved technical justification.

## Migration
Review existing JDBC repositories and Liquibase migrations. Do not mechanically rewrite working code or rewrite already-applied migrations. Plan a safe transition, preserving data and deployment compatibility.
