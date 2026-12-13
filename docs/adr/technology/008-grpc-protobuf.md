# TECHNOLOGY-008: gRPC and protobuf for internal network APIs

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Internal network calls require explicit typed contracts.

## Decision
Use versioned proto3 definitions for BFF -> core BC service adapters and future BC -> BC across runtime boundaries.

## Rules and responsibilities
Contract-first; generated stubs, deadlines, TLS/mTLS, authentication, backward-compatible field numbers, reserve removed fields; do not expose Java domain entities. Same-runtime BC calls remain Java/events. Lint and breaking-change checks use buf (decided 2026-12-13).

## Consequences
Code generation and compatibility overhead.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
