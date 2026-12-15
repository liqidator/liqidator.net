# BUSINESS/AUTHORIZATION-002: Authorization: temporary rule for user management

**Status:** Accepted  
**Date:** 2026-12-15  

## Context
The Authorization BC owns permission decisions (AUTHORIZATION-001) but has no permission model yet. The user management slice needs a rule for who may create, view and delete users.

## Decision
Temporarily, any authenticated user may create, view and delete users.

## Rules and responsibilities
The core enforces the rule itself on every call (authenticated = allowed); the BFF never replaces the core's check (ARCHITECTURE-005, ARCHITECTURE-012). Code applying the rule is marked `shortcut:` and points to this ADR. The rule ends when the Authorization BC provides a permission check for user management.

## Consequences
No protection between authenticated users until the rule is replaced. Not suitable for production data.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
