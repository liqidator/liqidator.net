# Persistence
Rules: TECHNOLOGY-016. Also TECHNOLOGY-005, -006, -012, -014; ARCHITECTURE-001, -009, -013.

Easy to get wrong:
- `@Transactional` names the BC's transaction manager.
- No network call inside a transaction, no transaction across two BCs.
- JPA types stay in `infrastructure.persistence.jpa`; ports speak domain types.
- Atomic invariants are database constraints. A new uniqueness constraint needs a business ADR.
- Read-modify-write needs `@Version`; a bulk update counts the version up itself.
- Assigned UUID ids need `Persistable.isNew`.
- Native SQL needs a comment with the reason, the alternatives and the trade-offs (point 6), and a PostgreSQL test.
- Applied Flyway migrations are never edited.
- Tests use PostgreSQL in a container with the BC's role.

Ask a human first: the list "Needs a human decision" in TECHNOLOGY-016, and point 11 (pessimistic locking, conflicts that users see).
