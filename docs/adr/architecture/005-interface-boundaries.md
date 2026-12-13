# ARCHITECTURE-005: Module APIs versus network APIs

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Java visibility and network exposure are different concepts.

## Decision
Java BC root package is its public module API; internal subpackages are private. External HTTP BFF contracts and internal protobuf service contracts live separately.

## Rules and responsibilities
Do not leak entities or provider SDKs into contracts. Authenticate and authorize both public and private endpoints.

## Consequences
Separate contract governance.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
