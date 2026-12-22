# TECHNOLOGY-011: Spring events and Modulith event registry

**Status:** Accepted direction  
**Date:** 2026-12-13  
**Amended:** 2026-12-22: durable messages use the outbox of TECHNOLOGY-023 instead of the Modulith publication registry.  

## Context
In-process reactions and reliability.

## Decision
Use Spring application events only for reactions inside one BC that may be lost in a crash. Messages between BCs and all critical processing use the outbox (TECHNOLOGY-023). The Modulith event publication registry is not used: it supports one database connection and transaction manager, and each BC has its own (TECHNOLOGY-014).

## Rules and responsibilities
Retries and idempotency; do not claim exactly-once.

## Consequences
Persistence and monitoring overhead.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
