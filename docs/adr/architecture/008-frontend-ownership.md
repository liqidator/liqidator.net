# ARCHITECTURE-008: Separate web and mobile frontend ownership

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Frontend toolchains differ.

## Decision
Web and mobile frontend projects live outside backend Gradle build and consume BFF public contracts.

## Rules and responsibilities
No direct BC access from frontend.

## Consequences
Contract version coordination.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
