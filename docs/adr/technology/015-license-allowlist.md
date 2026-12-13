# TECHNOLOGY-015: Dependency license allowlist

**Status:** Accepted  
**Date:** 2026-12-13

## Context
ARCHITECTURE-010 requires a license gate but did not define which licenses pass.

## Decision
Automatically allowed: Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, EPL-2.0, ISC, CC0-1.0, MPL-2.0. Any other or unknown license, including LGPL and GPL with Classpath Exception, fails the build until a human approves that dependency.

## Rules and responsibilities
Each human approval records dependency, version, license and reason in the repository. Approval is per dependency and version, not per license. License check tool: jk1 dependency-license-report Gradle plugin (decided 2026-12-13).

## Consequences
Some ecosystem libraries will need recorded approvals.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. CI demonstrates that a dependency with a non-allowlisted license fails the gate.
