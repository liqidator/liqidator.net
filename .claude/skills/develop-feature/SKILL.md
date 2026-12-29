---
name: develop-feature
description: Develop an approved feature end to end using Sonnet, tests and independent Opus review, then open an implementation PR.
argument-hint: <feature description>
model: sonnet
---

# Develop a feature

Read CLAUDE.md and applicable accepted ADRs. For missing architectural/business decisions use `/autonomous-development` discovery and human ADR approval first. No implementation before the approved decision is merged.

1. Understand scope, acceptance criteria and affected BCs; stop for material ambiguity or ADR conflicts.
2. Use Superpowers brainstorming only for unresolved details and writing-plans for complex work. Follow Ponytail's minimal complete implementation approach.
3. Work on `feature/<short-name>` from latest main; never commit directly to main or force-push. Apply TDD and preserve all structural checks, Spring Modulith tests, contracts and security boundaries.
4. Run focused tests and `./backend/gradlew -p backend build`; run relevant integration tests and frontend tests/build when touched. Do not weaken checks.
5. Dispatch independent `implementation-reviewer` (Opus) with baseline SHA, acceptance criteria, ADR references, diff and test results. Fix confirmed blocking findings and re-review up to two rounds; then stop if unresolved.
6. Create PR with actual verification evidence, reviewed head SHA and risks. Autonomous merge is allowed **only** if ARCHITECTURE-018 and `docs/autonomous-development-policy.md` are satisfied by the trusted GitHub gate. Never self-approve, bypass GitHub protection, or merge a protected/sensitive PR. If the gate is absent, leave PR for human merge.
7. Report PR URL, CI/review state, merge commit SHA if merged, deviations and outstanding issues. Do not claim completion without verification.
