# ARCHITECTURE-011: Architecture verification in CI

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-14: licensing removed from the Decision; dependency license governance and SBOM generation are no longer project requirements.  

## Context
Agentic coding risks boundary drift.

## Decision
Verify Modulith structure, Gradle project graph, prohibited BFF edges, protobuf compatibility and HTTP contracts on pull requests.

## Rules and responsibilities
Human reviews all new BC boundaries and extraction decisions.

## Consequences
Tests cannot prove correct domain design.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
