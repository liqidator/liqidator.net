# Explicit implementation gaps
- CycloneDX and automated license gate are mandatory ADR/CI requirements but not yet wired; do not merge dependency changes until implemented.
- Flyway is selected, but migrations and runtime integration are not implemented.
- gRPC .proto sample exists, but protobuf Gradle code generation, gRPC server/client and compatibility checks are not yet wired.
- HTTP/2 property is set; TLS/ingress negotiation and actual runtime behavior not verified.
- Dependency locking remains outstanding.
- CI enforcement: Phase 0 plan, Task 8. Until then `./gradlew build` is run by hand.
- Version catalog centralizes declarations; resolved graph still needs locking/verification.
