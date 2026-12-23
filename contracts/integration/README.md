# Internal network contracts
Protobuf definitions are the source of truth for BFF -> BC and cross-runtime BC -> BC. Versioning and compatibility required. No BFF-to-BFF calls.
Java messages and gRPC stubs are generated from `proto/` by one Gradle project per contract (`backend/shared/contracts/users-v1`, `identity-v1`); BC and BFF projects depend on those, never on each other.
