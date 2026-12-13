# BUSINESS/USERS-001: Users: immutable UUID identifier

**Status:** Accepted  
**Date:** 2026-12-13

## Context
User identity should not depend on email.

## Decision
User aggregate owns immutable UUID userId.

## Rules and responsibilities
No email as primary key.

## Consequences
Identity mapping needed.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
