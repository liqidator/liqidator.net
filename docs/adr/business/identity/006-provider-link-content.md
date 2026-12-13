# BUSINESS/IDENTITY-006: Identity: stored provider link

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Keycloak brokers Google, Facebook and future providers. The app sees Keycloak's subject, while the upstream account links live inside Keycloak. Replacing Keycloak (IDENTITY-003) must not lose the mapping between accounts and users.

## Decision
Identity stores both Keycloak's issuer + subject (used for lookup on every login) and, per linked upstream account, the provider alias + upstream subject, mapped to userId.

## Rules and responsibilities
Unique (issuer, subject) and unique (provider, upstream subject). The Keycloak realm must expose the upstream provider and subject as token claims via broker mappers. The Keycloak first-broker-login flow must not link or merge accounts by email; this is configured as code and tested. No Keycloak SDK types in the Identity API.

## Consequences
Realm configuration is part of the contract. Upstream links are duplicated between Keycloak and Identity and must be kept consistent on link and unlink.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
