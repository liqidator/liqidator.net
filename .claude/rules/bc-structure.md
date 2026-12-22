# Bounded context structure

Decision and full rules: ARCHITECTURE-013 (`docs/adr/architecture/013-bc-internal-structure.md`). `ArchitectureTest` enforces it.

```
net.liqidator.app.core.<bc>
  api                               <Bc>Facade, its records and exceptions; @NamedInterface("api")
  application                       Default<Bc>Facade: use cases, transactions
  domain.model                      aggregates, value objects        e.g. User
  domain.repository                 ports                            e.g. UserRepository
  domain.event, domain.exception    when needed
  infrastructure.grpc               <Bc>GrpcService                  e.g. UsersGrpcService
  infrastructure.persistence.jpa    <Aggregate>JpaEntity, <Aggregate>JpaRepository (Spring Data),
                                    <Aggregate>RepositoryAdapter (implements the port)
```

- Create a package only when its first class appears.
- Dependencies point inward. Infrastructure uses everything; application uses api and domain; domain uses nothing else; api uses nothing else (except `MessageMetadata` from the messaging starter, ARCHITECTURE-015).
- gRPC services call the `api` facade, never repositories or persistence.
- Domain is plain Java. Application may use Spring (`@Service`, `@Transactional`), but no persistence or gRPC types.
- Mapping stays in the adapter until it is big enough for its own class. A facade is split into `<UseCase>Service` classes only once it mixes unrelated work.
- A new BC needs a human decision (ARCHITECTURE-003). After that, `ArchitectureTest` covers it without changes, but `detectsAllBoundedContexts` must list it.
