# Java documentation

Javadoc and comments describe intent, contracts and guarantees. Never invent business rules or architectural intent; if unsure, say so in the doc or ask.

## Javadoc
- MUST document public classes and interfaces, domain entities, aggregate roots and value objects.
- MUST document each public interface between bounded contexts (the BC's `api` package): capabilities, preconditions and postconditions, business guarantees, failure conditions, sync or async behavior, and transaction and consistency behavior where relevant. Do not expose details of the `application`, `domain` or `infrastructure` packages.
- MUST document non-obvious business operations and their side effects, and keep docs in step with code changes.
- SHOULD document transaction boundaries, concurrency assumptions and important exceptions.
- Use `@param`, `@return`, `@throws` only when they add information.
- MAY omit it on trivial accessors and self-explanatory record components.
- `@ConfigurationProperties` records: the class and every property, per TECHNOLOGY-021 Section 10 (`configuration.md`).

## Domain types
- Entities and aggregates: purpose, identity semantics, invariants, valid state transitions, relationships to other aggregates.
- Value objects: domain meaning, validation constraints, equality semantics, normalization.

## Inline comments
- Explain why, not what: non-obvious algorithms, business decisions, assumptions, workarounds. Cite the ADR when it helps.
- No restating comments, no commented-out code.
- Clear, concise English; no generic filler; do not repeat what names and types already say.
