# ARCHITECTURE-010: Open-source-only dependencies, license gate and SBOM

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Licensing and supply chain are architectural constraints.

## Decision
Only dependencies with verified open-source licenses may enter builds, including transitive dependencies and plugins.

## Rules and responsibilities
On any dependency change, generate CycloneDX SBOM from resolved graph; run automated license inventory/policy check in CI and block unknown/non-OSS licenses pending human review. Record license evidence; SBOM alone is not a license approval. Do not auto-approve strong copyleft (GPL, AGPL, LGPL) or ambiguous terms; weak file-level copyleft (EPL-2.0, MPL-2.0) is auto-approved only through the TECHNOLOGY-015 allowlist (clarified 2026-12-13).

## Consequences
Additional CI tooling and maintenance.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
