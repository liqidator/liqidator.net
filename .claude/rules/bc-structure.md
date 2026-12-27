# Bounded context structure
Rules: ARCHITECTURE-013. `ArchitectureTest` enforces them.

```
app.core.<bc>
  api                               <Bc>Facade, its records and exceptions; @NamedInterface("api")
  application                       Default<Bc>Facade: use cases, transactions; ports to external systems, e.g. EmailSender
  domain.model                      aggregates, value objects        e.g. User
  domain.repository                 repository ports                 e.g. UserRepository
  domain.event, domain.exception    when needed
  infrastructure.grpc               <Bc>GrpcService                  e.g. UsersGrpcService
  infrastructure.messaging          consumers of messages            e.g. EmailVerificationCodeHandler
  infrastructure.persistence.jpa    <Aggregate>JpaEntity, <Aggregate>JpaRepository (Spring Data),
                                    <Aggregate>RepositoryAdapter (implements the port)
  infrastructure.<technology>       other adapters                   e.g. mail
```

- Create a package only when its first class appears.
- A new BC needs a human decision (ARCHITECTURE-003). After that, `ArchitectureTest` covers it without changes, but `detectsAllBoundedContexts` must list it.
