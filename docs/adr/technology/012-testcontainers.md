# TECHNOLOGY-012: JUnit and Testcontainers

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Integration verification needs real dependencies.

## Decision
Use JUnit and Testcontainers for DB and gRPC integration tests.

## Rules and responsibilities
Run module verification and contract compatibility in CI.

## Consequences
Slower integration tests.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
