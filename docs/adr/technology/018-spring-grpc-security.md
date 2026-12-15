# TECHNOLOGY-018: Spring gRPC and Spring Security for internal calls and login

**Status:** Accepted  
**Date:** 2026-12-15  

## Context
TECHNOLOGY-008 mandates gRPC/protobuf for BFF -> core, and ARCHITECTURE-012 defines the login and token relay, but neither names the implementation. Hand-written gRPC interceptors would put security-critical token handling in custom code.

## Decision
Use Spring Boot's built-in gRPC server and client support (Spring gRPC) with stubs generated from `contracts/integration/proto`. Use Spring Security: in the BFF, `oauth2-client` for the OIDC authorization code login; in the core, the OAuth2 resource-server JWT support to validate the relayed access token on every gRPC call.

## Rules and responsibilities
Token validation is configured by issuer and audience only, without Keycloak types or SDK; it is transport security, not provider integration, so it lives in the apps' security configuration and not behind the Identity provider port (IDENTITY-001, TECHNOLOGY-007). Every gRPC call carries the user's access token and a deadline. gRPC reflection is disabled; any unauthenticated gRPC service (e.g. health) must be explicitly listed (ARCHITECTURE-012). Plaintext gRPC only in an explicit local profile.

## Consequences
Versions follow the Spring Boot BOM. Protobuf code generation becomes part of the Gradle build.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. Tests use the production token-validation configuration against a test key set and call every registered gRPC service without a token.
