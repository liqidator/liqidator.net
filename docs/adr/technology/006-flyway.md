# TECHNOLOGY-006: Flyway OSS migrations per BC

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-16: naming, roll-forward only, and expand-contract.  

## Context
Liquibase is explicitly rejected.

## Decision
Use OSS Flyway migrations owned by each BC.

## Rules and responsibilities
SQL versioned migrations in each BC; immutable after application, reviewed, tested against PostgreSQL; verify edition/license and features before use.

- Naming: `src/main/resources/db/migration/<bc>/V<n>__<what_changes>.sql` in the BC project, with consecutive integer versions.
- Roll forward only: a mistake is fixed by a new migration (Flyway OSS has no undo); recovery from a failed production migration is a database backup.
- A change that the running application version cannot tolerate (rename, drop, new `NOT NULL` without a default) is split expand-contract over separate releases.
- Data migrations are versioned migrations too, and must be safe on the production data volume.

## Consequences
Schema evolution coordination.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
