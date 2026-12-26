# BUSINESS/USERS-003: Users: profile ownership

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-26: date of birth.

## Context
Separate profile from login.

## Decision
Users owns firstName, lastName, email, date of birth and photo reference.

## Rules and responsibilities
No credentials or provider links in Users.

The date of birth is a calendar date without time or time zone, not in the future and not before 1900-01-01. No minimum age is decided. It may be missing: users created before this change, by another user or from an external provider have none; self-registration requires it. It is personal data: it is not part of lists and never logged.

## Consequences
BC coordination.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
