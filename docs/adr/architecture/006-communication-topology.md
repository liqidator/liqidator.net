# ARCHITECTURE-006: Allowed BFF and BC communication graph

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Prevent lateral channel coupling.

## Decision
BFF -> BC and BC -> BC allowed. BFF -> BFF forbidden. BC -> BFF forbidden.

## Rules and responsibilities
Across deployment boundaries use gRPC/protobuf; within same Modulith core use approved Java module APIs or domain events. BFF cannot depend on BC implementation projects.

## Consequences
Explicit topology constrains orchestration.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
