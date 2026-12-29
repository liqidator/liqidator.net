# Autonomous merge activation status

**NOT ACTIVE.** The `automerge-policy` check is a conservative path precheck only, not a trusted final merge gate. It intentionally cannot merge. The workflow changes themselves are protected and will fail the path precheck: this is expected for human-reviewed governance PRs.

## Implemented in this PR
- Align CLAUDE.md and `develop-feature` with accepted ARCHITECTURE-018.
- Add a fail-closed GitHub Actions path classifier for protected/sensitive files.

## Still required before enabling bot merges
- Verify repository settings and branch rulesets with admin credentials; require `build` and `secrets` by exact observed check names. Do not make `automerge-policy` globally required if it deliberately rejects human-only PRs; use a separate always-green classification report plus an eligibility gate scoped to bot merges.
- Build a trusted, privileged-but-least-authority gate outside untrusted PR code that validates the exact head SHA, fresh independent Opus verdict, actual CI conclusions, semantic risk, approvals and mergeability; then squash merges using expected head SHA. Do not use `pull_request_target` to execute untrusted PR code.
- Validate positive and negative test PRs (protected paths, stale SHA/review, missing checks, security risk), audit squash commit, and exercise failure/retry paths.
- Enable only after the human verifies all safeguards. Do not grant bypass privileges or relax required checks.
