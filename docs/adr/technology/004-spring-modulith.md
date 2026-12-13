# TECHNOLOGY-004: Spring Modulith package discovery and verification

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Need architectural enforcement.

## Decision
Core root net.liqidator.app.core; BC modules are direct subpackages; API at module root, implementation under internal.

## Rules and responsibilities
Test ApplicationModules.of(CoreApplication.class).verify(); named interfaces only where explicitly needed; do not treat Gradle subprojects as automatically discovered modules.

## Consequences
Only checks same runtime classpath.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
