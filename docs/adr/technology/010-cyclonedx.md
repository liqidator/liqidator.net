# TECHNOLOGY-010: CycloneDX SBOM generation

**Status:** Deprecated (2026-12-14)  
**Deprecation reason:** Dependency license governance and SBOM generation are no longer project requirements. Kept for history only; not a binding constraint.  
**Date:** 2026-12-13

## Context
Resolved dependencies need machine-readable inventory.

## Decision
Use open-source CycloneDX Gradle plugin centrally; generate direct and aggregate SBOMs on dependency changes and releases.

## Rules and responsibilities
Pin reviewed plugin version; store SBOM as CI artifact, compare changes, include transitive dependencies. Couple with separate license verification tool/policy.

## Consequences
SBOM does not itself establish OSS compliance.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
