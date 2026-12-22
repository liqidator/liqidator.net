# ARCHITECTURE-013: Layered internal structure of a bounded context

**Status:** Accepted  
**Date:** 2026-12-16  
**Amends:** TECHNOLOGY-004 and ARCHITECTURE-005 (where the public API and the private implementation of a BC live)  
**Amended:** 2026-12-22: `api` may use `MessageMetadata` of the messaging starter (ARCHITECTURE-015).  

## Context
TECHNOLOGY-004 and ARCHITECTURE-005 put a BC's public API in its root package and everything else under `internal`. They did not say how `internal` is organised. The Users BC grew `internal.domain`, `internal.application`, `internal.persistence` and `internal.grpc` with ad-hoc names, and its persistence types became hard to tell apart (`JpaUserRepository` next to `UserJpaRepository`). The other three BCs had only a facade. Only part of the layering was checked automatically.

## Decision
Every Java BC (`net.liqidator.app.core.<bc>`, one Gradle project each, ARCHITECTURE-007) uses these packages. A package exists only once a class belongs in it.

- `api`: the BC's public Java contract. `<Bc>Facade` and the records and exceptions it uses. A Spring Modulith named interface (`@NamedInterface("api")` in `package-info.java`), and the only package other modules may use.
- `application`: implements the use cases. `Default<Bc>Facade` implements the facade, orchestrates domain objects and ports, and owns use-case transactions.
- `domain`: the business model and its invariants.
  - `domain.model`: aggregates, entities, value objects and domain services.
  - `domain.repository`: repository ports (`<Aggregate>Repository`), in domain and JDK types only.
  - `domain.event`: domain events.
  - `domain.exception`: domain exceptions that are not part of the API.
- `infrastructure`: technical adapters, one subpackage per technology.
  - `infrastructure.grpc`: `<Bc>GrpcService`, which translates the contract to the facade and back.
  - `infrastructure.persistence.jpa`:
    - `<Aggregate>JpaEntity`: the JPA mapping.
    - `<Aggregate>JpaRepository`: the Spring Data interface.
    - `<Aggregate>RepositoryAdapter`: implements the domain port and maps between aggregate and entity.
  - `infrastructure.messaging`: consumers of other BCs' messages (TECHNOLOGY-023).
  - Further subpackages only for a real integration.

## Rules and responsibilities
Allowed dependencies inside a BC:
- application → api, domain
- infrastructure → api, application, domain
- domain → only domain
- api → only api

Forbidden:
- anything → infrastructure
- domain → application or api
- api → application or domain
- cycles between layers

Framework use per layer:
- **domain:** no Spring, JPA, Hibernate, JDBC, gRPC, Protobuf or generated contract classes.
- **application:** Spring is allowed (`@Service`, `@Transactional`); persistence frameworks, gRPC, Protobuf and contract classes are not.
- **api:** technology-independent; the only framework type is the `@NamedInterface` annotation. Published messages also use `MessageMetadata` from `liqidator-messaging-spring-boot-starter`, whose package uses the JDK only (ARCHITECTURE-015, TECHNOLOGY-023).
- **infrastructure:** any framework it adapts.

Further rules:
- **Domain model versus persistence model:** aggregates are plain Java (records where possible). JPA entities exist only in `infrastructure.persistence..`, and the adapter maps explicitly (TECHNOLOGY-016). Ports never extend Spring Data interfaces and never expose entities.
- **gRPC isolation:** generated contract classes appear only in `infrastructure.grpc`. A gRPC service calls the BC's `api` facade, never repositories, persistence classes or the database. Business rules live behind the facade.
- **Mapping:** stays in the adapter (and in the entity's two conversion methods) until it is big enough to deserve its own `<Aggregate>…Mapper` class. Separate mapper classes are not created in advance.
- **Use cases:** one `Default<Bc>Facade` per BC while its operations are small and cohesive. Split it into `<UseCase>Service` classes behind the facade once it mixes unrelated responsibilities.
- **Wiring:** adapters are package-private Spring beans. Persistence wiring that must name packages (the per-BC EntityManagerFactory, TECHNOLOGY-014) stays in the core app and names `<bc>.infrastructure.persistence.jpa`.
- **Older texts:** names such as `..internal.domain..` in older ADR texts (TECHNOLOGY-019) mean the corresponding layer package here.

## Alternatives
- **Keep `internal` with free-form subpackages:** no rules to break, but this is what produced the confusing names.
- **Hexagonal `adapter.in` / `adapter.out`:** the BCs have exactly two adapter technologies (gRPC in, JPA out). Naming the package after the technology tells a reader more than its direction, and the hexagonal port still exists as `domain.repository`.
- **One Gradle project per layer:** compile-time enforcement, but four times the projects and build configuration for rules that ArchUnit already checks. Layers are packages; Gradle projects stay one per BC.

## Relationship with Spring Modulith
- **Spring Modulith:** a BC is still one module (TECHNOLOGY-004). Modulith checks the boundaries between BCs. Only the `api` named interface is visible to other modules; `application`, `domain` and `infrastructure` are internal by Modulith's default for subpackages.
- **ArchUnit:** checks the layers inside each BC.
- Neither replaces the Gradle project-graph check (`verifyProjectGraph`).

## Consequences
- Deeper package paths, and one `package-info.java` per BC.
- The BC projects depend on `spring-modulith-api`, for the annotation only.
- The same names in every BC; a new BC follows the pattern without a decision.
- Moving a class to the wrong layer fails the build instead of waiting for review.
- ArchUnit cannot judge whether a rule belongs in the domain or the application. That remains review.

## Migration
Done in the change that introduced this ADR:
- **Users:** split into the four layers. Renamed: `UserEntity` → `UserJpaEntity`, `UserEntityRepository` → `UserJpaRepository`, `UserPersistenceAdapter` → `UserRepositoryAdapter`. The port moved from `application` to `domain.repository`.
- **Identity, Authorization, Notifications:** facade to `api`, implementation to `application`.
- **Unchanged:** the gRPC and HTTP contracts, Flyway migrations, the database schema and behaviour.

## Verification
`ArchitectureTest` in the core app, over all production classes under `net.liqidator.app.core.*`, so a new BC is covered automatically. ArchUnit fails rules that match no class. The rules:
- every BC class sits in one of the layer packages above, and infrastructure classes sit in a technology subpackage;
- the layer dependency rules and no layer cycles;
- domain, application and api framework limits;
- `@Entity` classes and Spring Data interfaces live in `infrastructure.persistence..` with their suffixes;
- port implementations there end in `RepositoryAdapter`;
- gRPC services live in `infrastructure.grpc` with the `GrpcService` suffix, and use only the `api` facade (no application, domain or persistence classes); generated contract, gRPC and Protobuf classes appear nowhere else in a BC;
- Spring Modulith `verify()` and the list of detected BCs.

The build's Lombok check applies its domain rules to `<bc>/domain/`.
