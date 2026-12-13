# ARCHITECTURE-007: Modular core with Gradle BC libraries

**Status:** Accepted  
**Date:** 2026-12-13

## Context
We need compile isolation and one initial runtime.

## Decision
Core app composes BC Gradle subprojects into one Spring Modulith application. BFF is a separate app.

## Rules and responsibilities
Gradle subprojects are build units; Modulith modules derive from packages. Verify assembled core classpath. Extraction needs human approval.

## Consequences
Shared runtime still couples scaling.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
