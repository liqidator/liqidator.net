# TECHNOLOGY-002: Central Gradle platform, catalog and conventions

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Maven-like parent intent without Maven inheritance.

## Decision
One Gradle root manages all versions via gradle/libs.versions.toml, shared platform BOM and common configuration.

## Rules and responsibilities
Subprojects declare only needed dependencies by aliases; no local versions. Shared java-library toolchain and test conventions in root; migrate to convention plugins when build logic grows. Dependency locking and verification before release.

## Consequences
Central config changes can affect many modules.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
