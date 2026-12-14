# ARCHITECTURE-010: Dependency License Governance

**Status:** Deprecated (2026-12-14)  
**Deprecation reason:** Dependency license governance and SBOM generation are no longer project requirements. Kept for history only; not a binding constraint.  
**Date:** 2026-12-13

## Context

The application uses third-party libraries and frameworks that may introduce licensing obligations.

Dependency license compliance must be maintained throughout the software development lifecycle.

However, strict license enforcement during local development creates unnecessary friction, particularly when dependencies contain incomplete or inconsistent license metadata.

The architecture must balance development productivity, automated governance, and release compliance.

## Decision

The project adopts a risk-based dependency license governance model.

License compliance is continuously monitored but enforced according to the development lifecycle.

### 1. Local Development

- License verification must not block compilation, testing, or local application execution.
- Developers and AI agents may introduce dependencies without prior human approval.
- License reports may be generated on demand.
- Unresolved license findings must remain visible and traceable.

### 2. Continuous Integration

- CI automatically generates dependency license reports.
- Newly introduced dependencies requiring review are identified.
- License findings are reported but do not block ordinary development builds.
- CI must preserve evidence of unresolved findings.

### 3. Release Governance

- License compliance is mandatory before release.
- Dependencies must have either an automatically allowed license or a documented exception.
- Unknown or unapproved licenses block release.
- AI agents cannot approve license exceptions.
- Human approval is required for exceptions.

### 4. License Classification

Dependencies are classified as:

**ALLOWED**
- License is included in the approved allowlist.

**REVIEW_REQUIRED**
- License is unknown, ambiguous, or not automatically allowed.

**APPROVED_EXCEPTION**
- The specific dependency and version have an explicitly documented human approval.

**BLOCKED**
- Dependency is explicitly rejected or remains unresolved at the release gate.

### 5. Responsibilities

**Development agents**
- Select appropriate dependencies.
- Prefer libraries with compatible licenses.
- Report newly introduced license risks.
- Never grant license exceptions autonomously.

**CI**
- Generate license reports.
- Identify dependencies requiring review.
- Preserve license verification results.

**Release process**
- Enforce mandatory license compliance.
- Reject unresolved license findings.
- Verify documented exceptions.

**Human maintainers**
- Review licensing exceptions.
- Approve or reject dependencies requiring review.
- Maintain exception records.

### 6. Implementation

TECHNOLOGY-015 defines:

- Approved license allowlist.
- License verification tooling.
- License normalization rules.
- Exception registry.
- Technical enforcement mechanisms.

ARCHITECTURE-010 defines governance principles and lifecycle enforcement.

## Consequences

### Positive

- Faster development feedback.
- Reduced interruptions during AI-assisted implementation.
- Automated license visibility.
- Mandatory compliance before release.
- Clear separation of development and release governance.

### Negative

- Unresolved findings may accumulate during development.
- Release preparation may require additional license reviews.
- CI must preserve accurate license reports.
- Dependencies introduced during development may later require replacement.

## Verification

- Local builds do not depend on successful license approval.
- CI produces dependency license reports.
- New unresolved findings are identifiable.
- Release verification fails for unresolved license findings.
- Approved exceptions are recorded and traceable.
- Automated tests verify enforcement behavior.
- TECHNOLOGY-015 remains consistent with this ADR.
