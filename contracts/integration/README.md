# Internal network contracts
Protobuf definitions are the source of truth for BFF -> BC and cross-runtime BC -> BC. Versioning and compatibility required. No BFF-to-BFF calls.
Java messages and gRPC stubs are generated from `proto/` by the `:shared:contracts:users-v1` Gradle project (`backend/shared/contracts/users-v1`); BC and BFF projects depend on that project, never on each other.
