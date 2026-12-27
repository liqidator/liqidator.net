# TECHNOLOGY-007: Keycloak as OpenID Connect provider

**Status:** Accepted
**Date:** 2026-12-13
**Amended:** 2026-12-27: the contract with the provider is OpenID Connect instead of a port with a Keycloak adapter; where Keycloak may be named.

## Context
Provider replacement desired.

## Decision
Keycloak is the identity provider, also as broker for external OIDC providers. Our applications depend on OpenID Connect, not on Keycloak: discovery document, authorization code flow, standard claims, end-session endpoint. That standard is the abstraction; we add no port of our own over it.

## Rules and responsibilities
- No Keycloak library, type or proprietary claim in the core, the BFF or the web app.
- Keycloak is named only in `infra/keycloak`, in its extension (TECHNOLOGY-027), and in the files that start the local environment. Comments elsewhere may point there.
- What cannot be expressed in OpenID Connect is one configuration value of the BFF: `app.bff.identity-provider.account-security-path`, the page where people manage their password and passkeys.
- The login is registered under the neutral name `oidc`, which also appears in the login and callback addresses.
- Pin a patched OSS release, configuration as code, secrets outside Git.

## Alternatives
- **A provider port with a Keycloak adapter:** nothing would call it. The applications only validate tokens.

## Consequences
Replacing Keycloak means: a new issuer and client, the value above, the extension with its pages (TECHNOLOGY-027), and moving the accounts. Our code stays.

## Verification
The BFF and core tests run against a made-up OpenID Connect provider without Keycloak.
