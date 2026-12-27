# ARCHITECTURE-003: Human-only decision on microservice extraction

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-27: creating a BC is stated in the Decision.  

## Context
Automated agents must not decide deployment boundaries.

## Decision
Only a human may authorize creating a BC, or splitting one into a standalone microservice.

## Rules and responsibilities
On every new BC, ask human whether it belongs in existing core or separate runtime. Ask again when scaling, ownership, reliability, data isolation or release requirements make extraction relevant. Until approved, no new microservice app, container deployment or separate service boundary. Record human approval in a new ADR.

## Consequences
Slower structural changes but explicit accountability.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
