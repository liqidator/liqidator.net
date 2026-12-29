# ARCHITECTURE-018: Conditional autonomous merge of implementation PRs

**Status:** Proposed
**Date:** 2026-12-29
**Related:** ARCHITECTURE-017, ARCHITECTURE-011, ARCHITECTURE-003

## Context
ARCHITECTURE-017 reserves every merge to `main` for a human. We want agents to deliver routine, approved implementation changes without repeated manual merges, while retaining human control of irreversible architectural, business and security decisions. A model's assertion of approval is not an enforceable GitHub control.

## Decision
**If this ADR is accepted by a human merging its PR**, it amends only the `merges into main` clause of ARCHITECTURE-017: a trusted automation identity MAY squash-merge a low-risk implementation PR when all enforced gates below pass. All other human-only decisions in ARCHITECTURE-017 and ARCHITECTURE-003 remain unchanged. Human merges ADR/specification PRs. The automated merge capability remains DISABLED until branch rules, required CI and a trusted gate are configured and tested.

## Rules
1. Only implementation PRs tied to human-approved requirements/ADRs are eligible. The ADR approval PR itself is never auto-merged.
2. Auto-merge is **squash only**: exactly one commit is added to `main` for each PR. No merge commit, no rebase fallback. Delete merged feature branches where safe.
3. The bot must verify the exact PR head SHA, current base, mergeability, successful mandatory CI, independent Opus review verdict for that SHA, and zero unresolved blocking findings. Any update invalidates prior review evidence.
4. GitHub protection/rulesets are authoritative. The bot must have no bypass/admin permission and must not approve its own PR. Model review alone cannot satisfy a GitHub required human review.
5. Changes to ADRs, agent governance, CI/workflows, infrastructure, security/authentication, secrets, destructive migrations, data deletion, production deployment, or BC creation/extraction require human approval and merge. Protected paths are specified in the operational policy; a path allowlist alone does not replace semantic review.
6. Failed, missing, stale or ambiguous verification means STOP, not fallback. No forced pushes or weakened checks. Production deployment is a separate approval.
7. The final report records PR URLs, reviewed SHA, checks, verdict, squash commit SHA, exclusions and unresolved risks.

## Alternatives
- Human merges every PR: simplest authority model but limits unattended delivery.
- Agents merge any green PR: faster but CI cannot establish business/architecture correctness and creates an unsafe self-approval path.
- Merge/rebase commits: preserve granular commits but conflict with the desired one-PR-one-commit history.

## Consequences
Routine implementation can complete unattended after architecture approval. A trusted external gate, protected GitHub settings and audit evidence add operational complexity. False-positive review remains a residual risk; sensitive changes stay human-only.

## Verification
Verify repository merge methods allow squash only, protected `main` rules are active, mandatory CI/check names are enforced, the bot cannot bypass rules, stale reviews invalidate eligibility, protected changes are rejected, and test PRs exercise both allowed and blocked cases. See `docs/autonomous-branch-rules.md` and `docs/autonomous-development-policy.md`.
