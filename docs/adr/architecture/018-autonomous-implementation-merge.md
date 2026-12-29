# ARCHITECTURE-018: Conditional autonomous merge of implementation PRs

**Status:** Accepted upon human merge of this PR (not effective while PR is open)
**Date:** 2026-12-29
**Related:** ARCHITECTURE-017, ARCHITECTURE-011, ARCHITECTURE-003

## Context
ARCHITECTURE-017 reserved every merge to `main` for a human. We want agents to deliver routine, approved implementation changes without repeated manual merges, while retaining human control of irreversible architectural, business and security decisions. A model's assertion of approval is not an enforceable GitHub control.

## Decision
After a human merges this ADR PR, a trusted automation identity MAY squash-merge a low-risk implementation PR when all enforced gates below pass. This amends only the merge-authority clause of ARCHITECTURE-017. All other human-only decisions remain unchanged. Human merges ADR/specification PRs. Automated merges remain DISABLED until branch rules, required CI and a trusted gate are configured and tested.

## Rules
1. Only implementation PRs tied to human-approved requirements/ADRs are eligible. The ADR approval PR itself is never auto-merged.
2. Auto-merge is **squash only**: one commit on `main` per PR. No merge commit or rebase fallback. Delete merged feature branches where safe.
3. The bot verifies exact PR head SHA, current base, mergeability, successful mandatory CI, independent Opus review for that SHA and zero unresolved blockers. Updates invalidate review evidence.
4. GitHub protection/rulesets are authoritative. Bot has no bypass/admin permission and cannot self-approve. Model review alone cannot satisfy a required GitHub human approval.
5. ADRs, agent governance, CI/workflows, infrastructure, security/authentication, secrets, destructive migrations, data deletion, production deployment and BC creation/extraction require human approval and merge. Path filtering does not replace semantic review.
6. Failed, missing, stale or ambiguous verification means STOP. No force push or weakened checks. Production deployment is separate.
7. Final report records PR links, reviewed SHA, checks, verdict, squash commit SHA and unresolved risks.

## Alternatives
- Human merges every PR: simple but limits unattended delivery.
- Agents merge any green PR: unsafe self-approval path.
- Merge/rebase commits: conflict with one-PR-one-commit history.

## Consequences
Routine implementation may complete unattended after architecture approval, with operational complexity and residual review risk. Sensitive changes remain human-only.

## Verification
Verify squash-only merge methods, protected `main`, required CI, no bot bypass, stale review invalidation, protected path rejection and positive/negative test PRs. See `docs/autonomous-branch-rules.md` and `docs/autonomous-development-policy.md`.
