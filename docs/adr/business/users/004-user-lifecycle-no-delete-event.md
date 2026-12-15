# BUSINESS/USERS-004: Users: lifecycle with soft delete and no delete event

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-15 (Proposed): deletion is a soft delete; hard delete and retention stay undecided.  

## Context
User deletion was not decided. The user management slice needs users to be deletable without deciding retention or notifying other BCs.

## Decision
Create and update lifecycle/events allowed. Deleting a user is a soft delete: Users records the deletion time (`deleted_at`) and keeps the row. A deleted user is never returned by the Users public API and cannot be restored through it. UserDeleted event and hard-delete workflow remain out of scope.

## Rules and responsibilities
Do not implement or publish UserDeleted. Do not physically delete user rows. Deleting an already-deleted user succeeds and changes nothing (retry-safe). Creating a user with the same attributes as a deleted one yields a new userId (USERS-001, USERS-002). Hard delete semantics and retention require a future human decision.

## Consequences
Deleted users' personal data stays in the `users` schema until a retention decision exists. Other BCs are not told about a deletion; Identity links to a deleted user may remain.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. A test proves that a delete leaves the row with `deleted_at` set.
