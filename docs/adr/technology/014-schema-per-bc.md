# TECHNOLOGY-014: PostgreSQL schema, role and Flyway run per BC

**Status:** Accepted  
**Date:** 2026-12-13

## Context
TECHNOLOGY-005 and TECHNOLOGY-006 assign tables and migrations to each BC but did not define the layout.

## Decision
One PostgreSQL database with one schema per BC, named after the BC. Each BC has its own database role with privileges only on its own schema, and its own Flyway run with its history table in that schema.

## Rules and responsibilities
Migrations live in the BC project. No grants across schemas; cross-BC data access goes through module APIs or events. Spring Boot's single auto-configured Flyway is replaced by explicit per-BC configuration in the core app.

## Consequences
The database itself blocks cross-BC table access, and extracting a BC is simpler. Separate roles mean separate connections, so no local transaction spans two BCs; cross-BC workflows must be retry-safe (ARCHITECTURE-009).

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. A test verifies that a BC role cannot read another BC's schema.
