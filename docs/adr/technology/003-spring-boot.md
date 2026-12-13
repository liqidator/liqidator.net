# TECHNOLOGY-003: Spring Boot supported and patched line

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Stable supported runtime needed.

## Decision
Use supported Spring Boot minor and patch, compatible with Modulith.

## Rules and responsibilities
Manage Boot dependencies through central BOM; confirm support before upgrading.

## Consequences
Periodic minor upgrades.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
