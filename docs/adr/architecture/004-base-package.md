# ARCHITECTURE-004: Base package net.liqidator.app

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Packages must be predictable for module discovery.

## Decision
All backend application packages start with net.liqidator.app.

## Rules and responsibilities
Core root net.liqidator.app.core; BCs net.liqidator.app.core.users, identity, authorization, notifications. BFF root net.liqidator.app.bff. Keep one BC per direct child of core.

## Consequences
Renaming later affects generated code and imports.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
