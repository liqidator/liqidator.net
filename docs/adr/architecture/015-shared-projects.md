# ARCHITECTURE-015: Shared contracts and libraries

**Status:** Accepted  
**Date:** 2026-12-22  
**Amended:** 2026-12-26: the Keycloak extension (TECHNOLOGY-027).  
**Amends:** ARCHITECTURE-004 (a package root for shared code), ARCHITECTURE-013 (what `api` may use), TECHNOLOGY-021 (configuration prefix of a shared library)  
**Related:** ARCHITECTURE-001, -003, -006, -007, -008; TECHNOLOGY-002, -008, -023, -024  

## Context
Two kinds of code belong to no single BC and not to the BFF: generated contract code, and technical code that several BCs or the BFF need in the same form, first of all reliability (TECHNOLOGY-023, -024). The contracts have a Gradle project (`backend/contracts/users-v1`). Technical libraries have no place, and `verifyProjectGraph` rejects a new kind of project until a rule exists.

## Decision
The backend gets a third area next to `bc` and `bff`:

```
backend/
  apps/  bc/  bff/  platform/
  shared/
    contracts/users-v1                 generated Java code of the network contracts (moved from backend/contracts)
    libs/liqidator-messaging-spring-boot-starter     message metadata, correlation
    libs/liqidator-outbox-spring-boot-starter        outbox and inbox
    libs/liqidator-idempotency-spring-boot-starter   idempotency keys
    libs/liqidator-resilience-spring-boot-starter    retry and circuit breaker for remote calls
```

The Gradle paths are `:shared:contracts:<name>` and `:shared:libs:<name>`.

Every library is a Spring Boot starter. The generated contract projects are not libraries and stay plain Java projects.

The contract sources (`contracts/integration/proto`, `contracts/external`) stay at the repository root. They are not Java, the web app reads them too, and the breaking-change checks compare them with the same path on `main`.

## Rules and responsibilities
**Dependencies.** Everything not listed is forbidden. `:platform` is allowed everywhere.

| From | May use |
|---|---|
| `:shared:contracts:*` | no other project |
| `:shared:libs:*` | other `:shared:libs:*` |
| `:bc:*` | as today, plus `:shared:contracts:*` and `:shared:libs:*` |
| `:bff:*`, `:apps:bff-app` | as today, plus `:shared:contracts:*` and `:shared:libs:*`, but not the outbox and idempotency starters: the BFF has no database (ARCHITECTURE-002) |
| `:apps:core-app` | as today, plus `:shared:contracts:*` and `:shared:libs:*` |
| `:keycloak:extension` | no other project; no other project may use it (TECHNOLOGY-027) |

**Content of a library.**
- Technical code only. No business rule, no BC's name or type, and no contract class.
- No shared business state. Where a library needs a table, each BC creates its own in its own schema (ARCHITECTURE-001, TECHNOLOGY-014). The one exception is the technical schema `outbox`, whose migrations the core app owns (TECHNOLOGY-023).
- Not a place for helpers or constants. TECHNOLOGY-021 Section 3 still forbids a shared constants module.
- A new library needs a second real user, or an ADR that names it. A project is created only when its first class appears.

**Starters.**
- Name: `liqidator-<topic>-spring-boot-starter`. The name never begins with `spring-boot`, which Spring reserves.
- One Gradle project per starter, holding both the code and the auto-configuration. Split it only when the auto-configuration gets optional parts.
- Auto-configuration classes are listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`. Adding the dependency is enough; an application can replace a bean (`@ConditionalOnMissingBean`).
- No component scan, `@EntityScan` or `@EnableJpaRepositories` in a starter: they would change what the application itself scans.
- **What belongs to one BC is not guessed.** Each BC has its own data source and transaction manager (TECHNOLOGY-014). The starter configures the shared parts, and the BC's persistence configuration in the core app declares one bean that names its data source, transaction manager and schema.
- SQL for a starter's tables is shipped as a template outside `db/migration`. Each BC copies it into its own migrations (the core app for the schema `outbox`), and startup fails if a table is missing.

**Packages.** Libraries use `net.liqidator.app.shared.<topic>`, for example `net.liqidator.app.shared.messaging`; the auto-configuration is in its subpackage `autoconfigure`. This is outside `net.liqidator.app.core`, so Spring Modulith does not take a library for a BC. Generated contract packages are unchanged.

**BC `api` packages** may use `MessageMetadata` from `liqidator-messaging-spring-boot-starter`, because a published event carries its metadata. The package `net.liqidator.app.shared.messaging` therefore uses the JDK only; Spring appears only in its `autoconfigure` subpackage, which `api` must not use.

**Configuration.** A library owns the prefix `liqidator.<library group>.*`, here `liqidator.reliability.<topic>.*`. The rest of TECHNOLOGY-021 applies unchanged.

**Extraction.** A BC that is extracted takes the libraries along as ordinary dependencies. This decision does not make extraction more or less likely; that stays a human decision (ARCHITECTURE-003).

## Alternatives
- **`shared/` at the repository root:** backend Gradle projects must stay inside `backend/` (ARCHITECTURE-008).
- **One `liqidator-reliability` starter:** the BFF would receive JDBC and transaction code it cannot use.
- **Plain libraries with configuration in each app:** no auto-configuration to understand, but every app and every later extracted BC repeats the wiring.
- **Copies per BC:** no coupling, but subtle concurrency code would be fixed in one place and forgotten in others.
- **Published, versioned artifacts:** needed only when BCs are released separately.

## Consequences
- A change in a library affects every BC at once; its tests must cover it without relying on a BC.
- Moving `users-v1` changes the project path in the build files and moves its lock file; packages and contracts stay the same.

## Migration
1. Move `backend/contracts/users-v1` to `backend/shared/contracts/users-v1`; extend `verifyProjectGraph` and `verifyPackageLayout`; update `contracts/integration/README.md` and `docs/implementation-gaps.md`.
2. Add each library together with its first use.

## Verification
`verifyProjectGraph` enforces the table and `verifyPackageLayout` the package root. ArchUnit rules check that libraries use no `net.liqidator.app.core`, `.bff` or `.contracts` class and that the messaging package outside `autoconfigure` uses only the JDK. Each starter has `ApplicationContextRunner` tests: active by default, replaced by the application's own bean, disabled, and invalid configuration. Whether a library's content is technical is review.
