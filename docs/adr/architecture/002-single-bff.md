# ARCHITECTURE-002: One BFF for every frontend platform

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Web and mobile share most API needs.

## Decision
One BFF composes and adapts client-facing APIs for web and mobile.

## Rules and responsibilities
BFF does not own domain state. Channel-specific adapters only where justified.

## Consequences
Shared deployment scaling and release coupling.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
