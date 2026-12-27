# ARCHITECTURE-012: Client authentication and identity propagation

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Web and mobile clients authenticate through an OpenID Connect provider (TECHNOLOGY-007). The BFF calls the core over gRPC (TECHNOLOGY-008), and the core must know which user is acting.

## Decision
Web: the BFF runs the OIDC authorization code flow and keeps tokens server-side; the browser receives only an HttpOnly, Secure, SameSite session cookie. Mobile: the app runs OIDC authorization code with PKCE and sends a bearer access token to the BFF. The BFF relays the user's access token to the core in gRPC metadata; the core validates it again (signature, issuer, audience, expiry).

## Rules and responsibilities
No tokens in browser storage. Cookie sessions require CSRF protection. The core never trusts a user identity asserted by the BFF without a valid token. Service-to-service mTLS (TECHNOLOGY-008) is in addition to, not instead of, the user token. Unauthenticated endpoints are limited to explicitly listed health/readiness probes.

## Consequences
Two authentication paths in the BFF. Web sessions need a session store suitable for more than one BFF instance (open). Access token audience must include the core.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
