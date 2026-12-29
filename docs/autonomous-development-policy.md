# Proposed autonomous development and auto-merge policy

**Status: PROPOSAL ONLY. No auto-merge is enabled.** Existing CLAUDE.md and ARCHITECTURE-003/017 require human merges. First approve a separate ADR changing merge authority; do not treat this document as an override.

## Human-only gate
- Opus discusses requirements and all relevant ADR categories; the human reviews and merges the ADR-only PR.
- Human approval remains mandatory for new/extracted bounded contexts, ADR semantic changes, security boundary changes, destructive migrations, production deployment, and weakening any tests/checks.

## Eligible implementation PR
- Only allowlisted feature branches and low-risk paths; exclude `docs/adr/**`, `.github/**`, `.claude/**`, `infra/**`, auth/security, migrations, secrets, billing and deployment changes by default.
- No changes to approved architecture, public contracts or protected checks without a separate human decision.
- PR is up-to-date with protected base; no merge conflicts; no unresolved blocking findings.
- Required CI checks pass on the **exact current head SHA**: backend build including structural/architecture tests, relevant integration tests, frontend tests/build when touched, security/secret scanning and any repository-required checks.
- Independent Opus review is recorded with verdict and reviewed head SHA. A model review is advisory, not a substitute for GitHub required human approval where configured.
- No self-approval, no bypass, no force-push. Trusted bot/service account performs merge only after GitHub rulesets/branch protection verify gates.
- **Autonomous merges MUST use squash only** (`gh pr merge --squash` or GitHub API merge method `squash`), then delete the feature branch. Never use merge commits or rebase merge as fallback. If squash is unavailable, STOP and request human intervention.
- Any failed or unavailable check, stale review, protected-path change, missing permission or unknown risk means **do not merge**; escalate.

## Rollout
1. Shadow mode: PRs and reports, all merges human.
2. After accepted ADR and protected branch rules, allow bot squash-merge for a narrowly scoped pilot with audit logging.
3. Expand only after measuring false approvals, rollback incidents and review quality.

## Operational safeguards
Use least-privilege GitHub token, concurrency control, idempotent retries, a finite remediation budget, audit log and explicit deployment separation. A prompt alone cannot enforce these guarantees. Document required check names after verifying repository settings. This proposal intentionally does not modify CI or branch protection.
