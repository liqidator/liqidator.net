# Explicit implementation gaps
- CycloneDX and automated license gate are mandatory ADR/CI requirements but not yet wired; do not merge dependency changes until implemented.
- Flyway is selected, but migrations and runtime integration are not implemented.
- gRPC .proto sample exists, but protobuf Gradle code generation, gRPC server/client and compatibility checks are not yet wired.
- HTTP/2 property is set; TLS/ingress negotiation and actual runtime behavior not verified.
- Verification checksums were recorded from the first download (trust on first use); they detect later changes, not an already compromised artifact.
- CI enforcement: Phase 0 plan, Task 8. Until then `./gradlew build` is run by hand.
