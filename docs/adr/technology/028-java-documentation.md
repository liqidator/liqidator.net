# TECHNOLOGY-028: Java documentation

**Status:** Accepted
**Date:** 2026-12-27
**Related:** ARCHITECTURE-005, -013; TECHNOLOGY-021

## Context
Modules are used through their interfaces, often by agents that see only those. Without a rule, comments either repeat the code or invent reasons. This standard stood until now only in the agent instructions.

## Decision
Javadoc and comments describe intent, contracts and guarantees. They never invent a business rule or an architectural reason; whoever is unsure says so in the text, or asks.

## Rules and responsibilities
**Javadoc is required for**
- public classes and interfaces, entities, aggregate roots and value objects;
- each method of a BC's `api`: what it does, preconditions and postconditions, business guarantees, when it fails, whether it is synchronous, and its transaction and consistency behavior where that matters. It does not mention the packages behind the `api`;
- business operations that are not obvious, with their side effects;
- `@ConfigurationProperties` records and each of their properties (TECHNOLOGY-021 Section 10).

It should also state transaction borders, assumptions about concurrency and important exceptions. `@param`, `@return` and `@throws` appear only when they add information. Trivial accessors and self-explanatory record components need none.

**Domain types.** Entities and aggregates: purpose, identity, invariants, valid changes of state, relations to other aggregates. Value objects: meaning, validation, equality, normalization.

**Comments** explain why, not what: an algorithm that is not obvious, a business decision, an assumption, a workaround. They cite the ADR when that helps. No restating of code, no code that is commented out.

**Language.** Short, clear English. Documentation changes together with the code.

## Alternatives
- **Javadoc on everything, checked by a tool:** produces filler that hides the useful sentences.
- **No rule:** the contracts between BCs would be known only from their implementation.

## Consequences
Interfaces take longer to write. A wrong comment is a defect.

## Verification
Review. A test checks that every configuration property has a description (TECHNOLOGY-021).
