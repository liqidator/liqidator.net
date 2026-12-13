# BUSINESS/IDENTITY-001: Identity: separate from Users

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Login and profile differ.

## Decision
Identity owns provider link and authentication integration; Users owns profile.

## Rules and responsibilities
Link provider+subject to userId.

## Consequences
Registration coordination.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
