# Autonomous merge activation status

**NOT ACTIVE.** `automerge-policy` is a read-only path classifier. It reports `candidate` or `human_required`, but its successful CI conclusion does not authorize merging. Lookup errors classify as `human_required`. Its unit tests run in GitHub Actions.

## Implemented
- Align CLAUDE.md and `develop-feature` with accepted ARCHITECTURE-018 without removing existing feature-development safeguards.
- Add a conservative, non-blocking path classifier and unit tests. Governance PRs report `human_required` while CI remains green.

## Still required before enabling bot merges
- Verify repository settings and branch rulesets with admin credentials; require actual `build` and `secrets` checks by their observed names.
- Implement a trusted final gate outside untrusted PR code that validates current head SHA, independent Opus review evidence, CI conclusions, semantic risk, approvals and mergeability. Do not execute untrusted PR code in a privileged `pull_request_target` context.
- Enforce squash-only merging with expected head SHA and least-privilege bot identity. No bypass.
- Validate positive and negative test PRs (protected paths, stale SHA/review, missing checks, security risk), audit squash commit, and exercise failure/retry paths.
- Activate only after explicit human verification of all safeguards.
