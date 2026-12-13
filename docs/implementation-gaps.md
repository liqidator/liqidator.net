# Explicit implementation gaps
- CycloneDX and automated license gate are mandatory ADR/CI requirements but not yet wired; do not merge dependency changes until implemented.
- Flyway is selected, but migrations and runtime integration are not implemented.
- gRPC .proto sample exists, but protobuf Gradle code generation, gRPC server/client and compatibility checks are not yet wired.
- HTTP/2 property is set; TLS/ingress negotiation and actual runtime behavior not verified.
- Verification checksums were recorded from the first download (trust on first use); they detect later changes, not an already compromised artifact.
- CycloneDX SBOMs are generated on every build; storing them as a CI artifact and comparing changes: Phase 0 plan, Task 8.
- Build-plugin dependencies with advisories are raised by constraints in `backend/build.gradle.kts` (guava 33.7.2-jre, commons-lang3 3.18.0; versions in the catalog). Remove each override once the plugin ships a fixed version itself. Build-classpath advisories are not checked automatically.
- Gradle project edges (ARCHITECTURE-006/007/008, IDENTITY-005) and Java package roots (ARCHITECTURE-004) are enforced in `check` by `verifyProjectGraph` and `verifyPackageLayout`. A new kind of project (e.g. `:contracts:*` stubs) needs a rule there first.
- CI enforcement: Phase 0 plan, Task 8. Until then `./gradlew build` is run by hand.
