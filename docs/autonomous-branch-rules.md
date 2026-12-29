# Proposed GitHub branch rules for autonomous delivery

**Status: configuration proposal; not applied to GitHub.** Requires repository administrator action and acceptance of ARCHITECTURE-018. See GitHub documentation on rulesets and pull request merge methods.

## Repository Settings > General > Pull Requests
- Enable **Allow squash merging** only; disable **Allow merge commits** and **Allow rebase merging**. This enforces squash across the repository, including human merges. If humans need other methods, use a trusted automation gate for bots instead, but GitHub's repo-level squash-only setting is stronger.
- Prefer squash commit title = PR title; include PR number for traceability. Enable automatic deletion of head branches after merge.
- Enable GitHub auto-merge only after all prerequisites below are satisfied.

## Active branch ruleset: `main-protection`
- Target: default branch `main`; enforcement: **Active** (pilot first in Evaluate if available).
- Require a pull request before merging; block direct pushes, force pushes and branch deletion.
- Require linear history. **Note:** linear history alone also permits rebase; repository-level merge methods must enforce squash only.
- Require passing status checks, up-to-date branch before merging, and resolution of review conversations.
- Require at least one approval by a separate eligible GitHub identity where practical; dismiss stale approvals on new commits. A Claude/Opus textual verdict is not a GitHub review approval.
- Require checks from the expected GitHub Actions app/source where available. Use exact check names observed from actual runs, not guessed names.
- No bot bypass and no admin bypass for automation. Protect rule changes with human administrator access.

## Suggested required CI categories (confirm actual check names)
1. Backend Gradle build, including tests, Spring Modulith architecture verification and repository structural checks.
2. Frontend test/build when frontend is in scope. Avoid required jobs skipped by path filters; use always-present aggregate checks if needed.
3. Secret/security scanning and dependency checks as available.
4. Trusted `automerge-policy` status check: verify allowed paths and semantic risk flags, approved ADR/spec reference, independent Opus review evidence tied to current head SHA, and no outstanding blocking findings. This check must be implemented by trusted CI, not supplied by the PR author.

## Trusted merge gate
- Run under a least-privilege GitHub App/bot distinct from the implementation author where feasible.
- Read the PR diff, exact head SHA, required check conclusions, review status and protected paths using GitHub API. Re-check immediately before merge to avoid races.
- For eligible PRs only, request GitHub auto-merge with **squash**, or invoke the merge API with `merge_method: squash` and expected head SHA after all gates pass. Never fallback to rebase/merge commit.
- Stop on unknowns; audit decision, inputs, result and squash commit SHA.

## Human-only change classes
`docs/adr/**`, `.claude/**`, `CLAUDE.md`, `.github/**`, `infra/**`, authentication/security/authorization, secrets, database migrations with destructive risk, public contract changes outside approved scope, production deployment, and any new/extracted bounded context. These are examples; CI must classify semantic changes as well as paths.

## Rollout checklist
- [ ] Human merges ARCHITECTURE-018 proposal and aligns the old ARCHITECTURE-017 merge clause and agent entrypoints.
- [ ] Configure squash-only repository merge methods.
- [ ] Configure protected main ruleset with verified required check names.
- [ ] Implement trusted policy check and bot identity without bypass.
- [ ] Test eligible PR and negative cases (ADR edit, failed CI, stale review, changed SHA, destructive migration).
- [ ] Only then enable auto-merge; monitor and document rollback procedure.
