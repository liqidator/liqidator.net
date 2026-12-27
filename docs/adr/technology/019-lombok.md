# TECHNOLOGY-019: Lombok for selected boilerplate

**Status:** Accepted  
**Date:** 2026-12-16  
**Scope:** Java bounded contexts (domain, application, infrastructure)  
**Supersedes:** none  
**Amended:** 2026-12-27: the coding standard is part of this ADR; when the dependency is added.  

## Context
The backend uses DDD and hexagonal architecture (TECHNOLOGY-016, ARCHITECTURE-005). Constructor injection, loggers, getters and builders add repetitive code, mostly in the application and infrastructure layers. Java records already remove most boilerplate for immutable data.

## Decision
1. Allow Lombok as a compile-time-only annotation processor, applied selectively as follows. Records come first.
2. **Domain:** records for value objects; regular classes for entities and aggregates; invariants enforced explicitly. `@Getter` is selective, `@Value` only where a record is unsuitable, `@Builder` only when every construction preserves all invariants. `@Data`, class-level `@Setter` and Lombok-generated equality (`@EqualsAndHashCode`, `@Value`) are prohibited on entities and aggregates; identity equality is written by hand.
3. **Application:** records for immutable DTOs, commands and queries. `@RequiredArgsConstructor`, `@Slf4j` and `@Builder` (complex immutable structures) are allowed.
4. **Infrastructure:** selective use. `@Data` on JPA entities is prohibited; equality must not derive from mutable JPA fields; secrets, personal data and relationships are excluded from `toString()` (`@ToString(onlyExplicitlyIncluded = true)` or none).
5. **Everywhere:** no `@SneakyThrows`, `@Cleanup`, `val`/`var`, `@Synchronized` or `@UtilityClass`.
6. A project gets the dependency with the first class that uses it, not before (version catalog, dependency locks, verification metadata, per `docs/README.md`).

## Why Lombok over fully manual code, in selected cases
Constructor injection, loggers and builders for large immutable structures are mechanical and carry no domain meaning. Generating them reduces noise and removes a class of copy-paste errors (a forgotten field in a constructor). The standard limits Lombok to places where generated code has no hidden semantics.

## Why records stay preferred for value objects
Records are standard Java, need no annotation processor, are immutable by design, and give value-based equality and `toString` that is visible in the language specification. Lombok `@Value` is kept only as a fallback (for example, when inheritance-free but non-record shape or a builder is needed).

## Alternatives
- **No Lombok, records plus manual code:** most portable and tool-independent, but leaves repetitive constructors, loggers and builders.
- **Lombok everywhere including `@Data`:** least code, but generated setters, equality and `toString` break aggregate invariants, JPA identity semantics and can leak sensitive data.
- **IDE-generated boilerplate:** no build dependency, but the code must still be maintained by hand.
- **MapStruct, Immutables or AutoValue:** other generators; not needed for the stated cases and would add a different technology.

## Consequences
- Less boilerplate in application and infrastructure code.
- A new build-time dependency (annotation processor), a supply-chain surface and a Java-version compatibility concern (TECHNOLOGY-001); tool support relies on Lombok tracking new JDKs.
- Source reads differently from compiled bytecode; reviewers must know the annotations.
- Generated code can hide behavior, so the prohibitions above are essential.

## Verification
- `verifyLombokUsage` in the build rejects the prohibited annotations.
- `ArchitectureTest` applies unchanged.
