# ARCHITECTURE-005: Module APIs versus network APIs

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-16: the public module API moved from the BC root package to its `api` package (ARCHITECTURE-013).  

## Context
Java visibility and network exposure are different concepts.

## Decision
A Java BC's `api` package is its public module API; its other packages are private (ARCHITECTURE-013). External HTTP BFF contracts and internal protobuf service contracts live separately.

## Rules and responsibilities
Do not leak entities or provider SDKs into contracts. Authenticate and authorize both public and private endpoints.

## Consequences
Separate contract governance.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
