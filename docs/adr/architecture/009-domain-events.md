# ARCHITECTURE-009: Domain events and consistency ownership

**Status:** Accepted direction  
**Date:** 2026-12-13

## Context
Cross-BC reactions should avoid repository coupling.

## Decision
Publish immutable events for relevant domain facts; use direct module APIs for immediate needs.

## Rules and responsibilities
Idempotent handlers, transactional boundaries and durable delivery for critical flows; no ORM entities in events.

## Consequences
Eventual consistency costs.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
