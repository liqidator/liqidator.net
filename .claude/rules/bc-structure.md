# Bounded context structure

Applies to every BC under `backend/bc/<bc>`, package `net.liqidator.app.core.<bc>`.
Decisions: TECHNOLOGY-004 (public API at the module root, everything else under `internal`), TECHNOLOGY-016 (ports and adapters), ARCHITECTURE-005.

## Packages
- `<bc>`: the public API other modules may use. `<Bc>Facade`, plus the records and exceptions it returns or throws. Nothing else.
- `<bc>.internal.domain`: aggregates, value objects and their rules. Plain Java, with no Spring, JPA or other framework.
- `<bc>.internal.application`: `Default<Bc>Facade`, which implements the facade's use cases and holds use-case transactions. Also the ports the use cases need (`<Aggregate>Repository`). Ports use domain and JDK types only.
- `<bc>.internal.persistence`: the persistence adapter. Only this package knows JPA entities and Spring Data.
- `<bc>.internal.grpc`: the gRPC adapter. It only translates between the contract and the facade; rules live behind the facade.
- A BC with no domain yet may keep only `internal/Default<Bc>Facade`. Add a layer package when the first class for it appears, never empty ones in advance.

## Names: one suffix per role
- `<Bc>Facade` / `Default<Bc>Facade`: the public API and its implementation.
- `<Aggregate>`: the aggregate root, e.g. `User`.
- `<Aggregate>Repository`: the port in `application`, e.g. `UserRepository`.
- `<Aggregate>PersistenceAdapter`: implements the port, maps domain to entity and back, and translates persistence exceptions. E.g. `UserPersistenceAdapter`.
- `<Aggregate>Entity`: the JPA entity, e.g. `UserEntity`.
- `<Aggregate>EntityRepository`: the Spring Data interface for that entity, used only by the adapter. E.g. `UserEntityRepository`.
- `<Bc>GrpcService`: the gRPC service implementation, e.g. `UsersGrpcService`.
- Never name two types after the same role with different word order, such as `JpaUserRepository` next to `UserJpaRepository`.

## Dependencies
- grpc → root API. persistence → application (the port) and domain. application → domain. domain → nothing in the BC.
- Adapters never call each other. Nothing outside `internal.persistence` sees an entity.
- Adapter classes are package-private and reached through Spring injection, not imports.
- Enforced in part by `ArchitectureTest` and Spring Modulith `verify()`. The rest is review.
