# TECHNOLOGY-004: Spring Modulith package discovery and verification

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-16: the public API is the BC's `api` package (a named interface), the implementation its layer packages (ARCHITECTURE-013).  

## Context
Need architectural enforcement.

## Decision
Core root net.liqidator.app.core; BC modules are direct subpackages; API in the BC's `api` package, exposed as a Spring Modulith named interface; implementation in `application`, `domain` and `infrastructure` (ARCHITECTURE-013).

## Rules and responsibilities
Test ApplicationModules.of(CoreApplication.class).verify(); named interfaces only where explicitly needed; do not treat Gradle subprojects as automatically discovered modules.

## Consequences
Only checks same runtime classpath.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
