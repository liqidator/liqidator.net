# TECHNOLOGY-007: Keycloak adapter and identity brokering

**Status:** Accepted direction  
**Date:** 2026-12-13

## Context
Provider replacement desired.

## Decision
Keycloak behind provider-neutral Identity port; support external OIDC providers.

## Rules and responsibilities
No Keycloak types in Users model; pin patched OSS release, config as code, secrets outside Git.

## Consequences
Replacement requires migration.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
