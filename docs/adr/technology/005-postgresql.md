# TECHNOLOGY-005: PostgreSQL persistence and BC data ownership

**Status:** Accepted direction  
**Date:** 2026-12-13

## Context
Relational persistence.

## Decision
PostgreSQL with BC-owned schemas/tables.

## Rules and responsibilities
No cross-BC writes or direct repository access; credentials managed as secrets.

## Consequences
Shared DB infrastructure coupling.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
