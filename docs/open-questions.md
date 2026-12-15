# Pending decisions
- Login eligibility ownership in Identity is proposed, awaiting human confirmation.
- Hard delete semantics and retention are not approved; deletion is a soft delete (USERS-004). No UserDeleted event is defined or emitted.
- Exact supported patched versions of runtime/plugins require validation before CI/release.
- Protocol/gRPC adapter implementation and HTTP/2 TLS deployment tests are not yet implemented.
- Mobile frontend framework remains open (web: TECHNOLOGY-017).
- Web session store for multiple BFF instances (ARCHITECTURE-012).
- How the Angular app is served in production (same origin as the BFF, so the session cookie and the redirect URIs work without the dev proxy).
- Delivery mechanism for signup email verification (IDENTITY-005).
- Permission model for user management; temporary rule AUTHORIZATION-002 applies until then.
