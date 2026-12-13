# TECHNOLOGY-011: Spring events and Modulith event registry

**Status:** Accepted direction  
**Date:** 2026-12-13

## Context
In-process reactions and reliability.

## Decision
Use Spring application events; configure Modulith publication registry for critical processing.

## Rules and responsibilities
Retries and idempotency; do not claim exactly-once.

## Consequences
Persistence and monitoring overhead.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
