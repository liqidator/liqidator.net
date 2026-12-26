# BUSINESS/USERS-005: Users: profile source of truth versus Keycloak

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-26: date of birth; how profile editing in Keycloak is prevented.

## Context
Keycloak keeps its own email, first name, last name and, after self-registration, date of birth per user, which overlaps with the profile owned by Users (USERS-003).

## Decision
Users is the only source of truth for the profile. Keycloak profile claims are used once, to pre-fill the profile at registration (IDENTITY-005).

## Rules and responsibilities
After registration the application never reads profile data from Keycloak. Profile edits happen through the application only; profile editing in the Keycloak account console is disabled in every way Keycloak offers: the account console and its API (accounts lack the role) and profile actions started from a login link (switched off in the realm). The only edit is the confirmation before a self-registered account is finished (IDENTITY-005). No profile sync from Keycloak to Users.

## Consequences
Keycloak's copy may become stale; nothing may rely on it. The one exception is the email, which stays the login name and the address for recovery at Keycloak; changing it is not supported yet.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
