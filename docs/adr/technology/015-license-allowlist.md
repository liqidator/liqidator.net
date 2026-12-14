# TECHNOLOGY-015: Dependency License Policy

**Status:** Deprecated (2026-12-14)  
**Deprecation reason:** Dependency license governance and SBOM generation are no longer project requirements. Kept for history only; not a binding constraint.  
**Date:** 2026-12-13

## Context

ARCHITECTURE-010 requires dependency license compliance.

Strict license enforcement during early development introduces unnecessary friction, particularly when dependencies have incomplete or inconsistent license metadata.

The project requires a balance between development productivity and license compliance.

## Decision

Dependency licenses are classified into three categories:

1. **Automatically allowed:** Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, EPL-2.0, ISC, CC0-1.0, MPL-2.0.
2. **Requires review:** Unknown licenses and licenses not included in the allowlist.
3. **Approved exceptions:** Dependencies explicitly approved and recorded in the repository.

License compliance is enforced according to the development lifecycle.

### Local development

- License reports are available on demand.
- License findings do not block compilation or testing.
- Developers and AI agents may continue implementation.

### Pull requests

- License reports are generated automatically.
- New dependencies requiring review are identified.
- Findings are recorded for resolution before release.

### Release

- License compliance is mandatory.
- Unresolved license findings block release.
- Approved exceptions must be documented.

## Rules and responsibilities

- License verification uses the jk1 dependency-license-report Gradle plugin.
- The project maintains a repository-based exception registry.
- Human approval is required for exceptions.
- AI agents may investigate licenses and propose classifications.
- AI agents must not grant license exceptions autonomously.
- Existing approvals remain traceable.
- License verification must not be silently disabled.

## Consequences

- Normal development is not blocked by incomplete license metadata.
- License compliance remains a mandatory release requirement.
- Unresolved licensing risks must be addressed before distribution.
- Release processes require an explicit license verification step.

## Verification

- Local compilation and tests work independently of license verification.
- CI generates license reports.
- Release verification fails when unresolved license findings exist.
- Approved exceptions are traceable to repository records.
- Tests verify the license enforcement policy.
