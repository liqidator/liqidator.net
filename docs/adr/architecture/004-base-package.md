# ARCHITECTURE-004: Base package app

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-22: package root for shared libraries (ARCHITECTURE-015).  
**Amended:** 2026-12-26: package root for the Keycloak extension (TECHNOLOGY-027).  

## Context
Packages must be predictable for module discovery.

## Decision
All backend application packages start with app.

## Rules and responsibilities
Core root app.core; BCs app.core.users, identity, authorization, notifications. BFF root app.bff. Shared libraries app.shared (ARCHITECTURE-015). Keycloak extension app.keycloak (TECHNOLOGY-027). Keep one BC per direct child of core.

## Consequences
Renaming later affects generated code and imports.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
