# ARCHITECTURE-011: Architecture verification in CI

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-27: the checks are required before a merge; formatting, alert rules and names are listed.  
**Amended:** 2026-12-14: licensing removed from the Decision; dependency license governance and SBOM generation are no longer project requirements.  

## Context
Agentic coding risks boundary drift.

## Decision
Verify Modulith structure and layers, Gradle project graph, prohibited BFF edges, package roots, protobuf compatibility and HTTP contracts on pull requests. The same build also checks dependency locks, formatting, Lombok use, alert rules and the product's name. A pull request cannot be merged into `main` before the jobs `build` and `secrets` pass.

## Rules and responsibilities
Human reviews all new BC boundaries and extraction decisions.

The rule for `main` is a setting of the repository (branch protection), so it does not come along when the code is copied.

## Consequences
Tests cannot prove correct domain design.

## Verification
`./backend/gradlew -p backend build` runs every check; the workflow in `.github/workflows` runs it on GitHub.
