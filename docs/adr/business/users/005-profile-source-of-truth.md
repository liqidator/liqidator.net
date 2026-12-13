# BUSINESS/USERS-005: Users: profile source of truth versus Keycloak

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Keycloak keeps its own email, first name and last name per user, which overlaps with the profile owned by Users (USERS-003).

## Decision
Users is the only source of truth for the profile. Keycloak profile claims are used once, to pre-fill the profile at registration (IDENTITY-005).

## Rules and responsibilities
After registration the application never reads profile data from Keycloak. Profile edits happen through the application only; profile editing in the Keycloak account console is disabled or ignored. No profile sync from Keycloak to Users.

## Consequences
Keycloak's copy may become stale; nothing may rely on it.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
