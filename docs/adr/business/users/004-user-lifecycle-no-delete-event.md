# BUSINESS/USERS-004: Users: lifecycle without hard-delete event

**Status:** Accepted  
**Date:** 2026-12-13

## Context
User deletion is not yet decided.

## Decision
Create and update lifecycle/events allowed; UserDeleted event and hard-delete workflow are out of scope.

## Rules and responsibilities
Do not implement or publish UserDeleted. Deletion semantics require future human decision.

## Consequences
Deletion flows postponed.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
