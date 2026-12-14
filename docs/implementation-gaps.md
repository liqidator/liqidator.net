# Explicit implementation gaps
- Flyway is selected, but migrations and runtime integration are not implemented.
- gRPC .proto sample exists; buf lint and breaking checks against `main` run in `./gradlew build` (`verifyProtoContracts`, needs Docker). Protobuf Gradle code generation and gRPC server/client are not yet wired. `users.proto` keeps package `liqidator.users.v1` outside `liqidator/users/v1/`: lint rule PACKAGE_DIRECTORY_MATCH is ignored for that file, because moving it would break compatibility against `main`.
- HTTP/2 property is set; TLS/ingress negotiation and actual runtime behavior not verified.
- Verification checksums were recorded from the first download (trust on first use); they detect later changes, not an already compromised artifact.
- Build-plugin dependencies with advisories are raised by constraints in `backend/build.gradle.kts` (commons-lang3 3.18.0; version in the catalog). Remove each override once the plugin ships a fixed version itself. Build-classpath advisories are not checked automatically.
- Gradle project edges (ARCHITECTURE-006/007/008, IDENTITY-005) and Java package roots (ARCHITECTURE-004) are enforced in `check` by `verifyProjectGraph` and `verifyPackageLayout`. A new kind of project (e.g. `:contracts:*` stubs) needs a rule there first.
- BFF exposes no endpoints until Phase 4 authentication (ARCHITECTURE-012). Health probes are to be decided in Phase 7.
- CI workflow (`.github/workflows/build.yml`) runs `./gradlew build` on pull requests and pushes to `main`; its first GitHub run is still to be confirmed (Phase 0 plan, Task 8). Actions are pinned by commit SHA. `buf breaking` in CI compares against a local `main` that the workflow creates from `origin/main`.
