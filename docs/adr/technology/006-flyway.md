# TECHNOLOGY-006: Flyway OSS migrations per BC

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Liquibase is explicitly rejected.

## Decision
Use OSS Flyway migrations owned by each BC.

## Rules and responsibilities
SQL versioned migrations in each BC; immutable after application, reviewed, tested against PostgreSQL; verify edition/license and features before use.

## Consequences
Schema evolution coordination.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
