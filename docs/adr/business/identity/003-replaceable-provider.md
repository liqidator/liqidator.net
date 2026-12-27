# BUSINESS/IDENTITY-003: Identity: replaceable provider

**Status:** Accepted
**Date:** 2026-12-13
**Amended:** 2026-12-27: the contract with the provider is the OpenID Connect token, not a port with a Keycloak adapter.

## Context
Avoid vendor lock-in.

## Decision
Identity knows its provider only through the claims of a validated OpenID Connect access token. There is no port and no adapter per provider, because there is no call to abstract.

## Rules and responsibilities
No Keycloak SDK types and no Keycloak-specific claims in any BC. If Identity ever has to call a provider, that call gets a port in its `application` package (ARCHITECTURE-013). TECHNOLOGY-007 lists what else depends on the provider.

## Consequences
Accounts, passwords and passkeys still have to be migrated when the provider changes, and existing links hold the old issuer.

## Verification
`ArchitectureTest` keeps other libraries out of the domain; the tests of the first login use tokens of a made-up issuer.
