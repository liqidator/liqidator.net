# Explicit implementation gaps
- CycloneDX and automated license gate are mandatory ADR/CI requirements but not yet wired; do not merge dependency changes until implemented.
- Flyway is selected, but migrations and runtime integration are not implemented.
- gRPC .proto sample exists, but protobuf Gradle code generation, gRPC server/client and compatibility checks are not yet wired.
- HTTP/2 property is set; TLS/ingress negotiation and actual runtime behavior not verified.
- Verification checksums were recorded from the first download (trust on first use); they detect later changes, not an already compromised artifact.
- CycloneDX SBOMs are generated on every build; storing them as a CI artifact and comparing changes: Phase 0 plan, Task 8.
- Known advisories on the build-plugin classpath only (not in the applications): guava 33.7.1-jre GHSA-xxph-c9ww-hj94 (HIGH, via CycloneDX plugin), commons-lang3 3.16.0 GHSA-j288-q9x7-2f5v (MODERATE, via Spring Boot plugin). Not yet decided whether to override plugin dependencies.
- CI enforcement: Phase 0 plan, Task 8. Until then `./gradlew build` is run by hand.
