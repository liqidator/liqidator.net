---
name: autonomous-development
description: Run Opus-led discovery and human-approved ADR PR, then Sonnet delivery with independent Opus review and gated PR completion.
argument-hint: <feature request>
---

# Autonomous development

## Authority
CLAUDE.md and accepted ADRs take precedence. In particular ARCHITECTURE-003 and ARCHITECTURE-017 currently reserve all merges for humans. **Do not auto-merge until a separate accepted ADR explicitly changes this rule.** This skill does not grant merge permission.

## Phase 1: Discover (Opus)
1. Delegate to `architecture-facilitator` (model alias opus).
2. Use `superpowers:brainstorming` for unresolved requirements. Inspect relevant business, architecture and technology ADRs, existing code and contracts.
3. Ask the human grouped, decision-oriented questions. Identify acceptance criteria, alternatives, risks and affected bounded contexts.
4. Draft only necessary ADR additions/amendments, record decisions and create an ADR-only PR. Never merge it.
5. STOP and wait for a verified human merge of the ADR PR. Persist PR URL, base SHA, approved decisions and acceptance criteria in the PR or plan. On resume, verify the merged state from GitHub and reload the accepted ADRs; do not trust a conversational assertion alone.

## Phase 2: Plan (Opus)
6. Prepare a bounded implementation plan with tasks, dependencies, tests, rollback and PR boundaries using `superpowers:writing-plans`. If the approved architecture no longer supports the request, stop and return to Phase 1.

## Phase 3: Deliver (Sonnet)
7. Delegate bounded tasks to `delivery-implementer` (sonnet). Use worktrees/branches, Superpowers TDD and Ponytail's minimal complete solution. Never commit to main.
8. Run focused tests, `./backend/gradlew -p backend build`, and applicable frontend tests/build. Never weaken checks to pass CI.
9. Delegate independent review to the existing `implementation-reviewer` (opus). Review against requirements, accepted ADRs, security, tests and actual diff. Do not let implementer self-approve.
10. Sonnet remediates confirmed blockers and reruns checks. At most two remediation rounds, then stop and report. Non-blockers are documented.
11. Create an implementation PR. Auto-merge ONLY if an accepted ADR permits it, branch protections enforce all mandatory checks, independent review evidence is current for the exact head SHA, no protected paths or risk triggers apply, and a trusted external automation identity is authorized. Otherwise leave PR open for human merge. Never bypass protection or use force push. **When authorized, use squash merge exclusively** (`gh pr merge --squash` or API `merge_method: squash`), then delete the branch. Never fall back to merge commits or rebase merge; stop if squash is unavailable.

## Phase 4: Report
12. Verify merged state rather than assuming success. Report feature scope, ADR PR and implementation PR links, commits, checks, review findings, remaining risks, deployment status and any unfinished work. Production deployment is never implied by merge.

## Stop immediately
Ask one concrete blocking question when requirements are materially ambiguous, an accepted ADR conflicts, a new BC/extraction is needed, security/data loss or destructive migration risk arises, CI cannot be verified, review remains blocked, or merge authority is absent. Ordinary implementation choices do not require human input.
