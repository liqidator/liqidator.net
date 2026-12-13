# ARCHITECTURE-001: BC ownership and responsibility

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Domain boundaries must remain stable across implementation choices.

## Decision
Users owns profile and userId; Identity owns authentication and provider links; Authorization owns permission decisions; Notifications owns delivery.

## Rules and responsibilities
Each BC owns its model, application logic, persistence, migrations and events. Cross-BC repository/table access forbidden.

## Consequences
Requires explicit contracts and workflows.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
