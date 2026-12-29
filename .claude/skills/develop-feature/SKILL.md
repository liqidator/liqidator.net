---
name: develop-feature
description: Develop one complete feature end to end. Understand it, plan it, implement and verify it, get one independent Opus review, fix blocking findings, then open a pull request. Use when the user asks to build, add or implement a feature (also /develop-feature <description>).
argument-hint: <feature description>
model: sonnet
---

# Develop a feature

The flow is feature → implementation → tests → one independent review → fixes → pull request.

The main session (Sonnet) writes the code and makes the fixes. The `implementation-reviewer` agent (Opus) reviews the finished feature. The human approves new architectural decisions and merges protected pull requests; only eligible low-risk implementation PRs may use the trusted autonomous merge gate under ARCHITECTURE-018.

Run the phases in order. Don't stop to ask for approval between ordinary steps.

## Binding everywhere
- CLAUDE.md and the accepted ADRs.
- Creating a BC, extracting a BC into a microservice, and changing an ADR are HUMAN ONLY. Protected PRs require human merge.
- Never weaken any of these:
  - Spring Modulith verification (`ArchitectureTest`)
  - the build's structural checks: `verifyProjectGraph`, `verifyPackageLayout`, `verifyLocksMatchCatalog`, `verifyLombokUsage`, `verifyProductName`, `verifyProtoContracts`, `verifyHttpContracts`, `verifyAlertRules`, `checkFormat`
  - BC and package boundaries
  - security
  - existing tests
- Never work on `main`. Never force-push. Never bypass GitHub protections.

## A: Understand
1. Restate the feature in your own words, with its acceptance criteria.
2. Identify the modules and BCs it affects.
3. Read only the relevant parts:
   - `docs/README.md`
   - the ADR indexes
   - the ADRs and code that the feature touches.

   Treat accepted ADRs as settled; don't reconsider them.
4. **Stop and ask the human** only if one of these applies, with a concrete question:
   - a requirement is missing and would change what gets built;
   - the feature genuinely needs a new architectural decision;
   - the feature needs a new BC or an extraction.

## B: Plan
- **Simple, well-defined feature:** a short checklist in your todo list. No plan file.
- **Complex feature** (several modules, new contracts or data, unclear design):
  1. Use `superpowers:brainstorming` only for the parts that are open.
  2. Then use `superpowers:writing-plans` to write a concise plan in `docs/superpowers/plans/`. Cover:
     - the outcome
     - the affected components
     - the steps
     - the acceptance criteria
     - how it will be verified

  Keep implementation detail out of it.
- Get human approval only for a new architectural decision or a significant clarification of requirements.

## C: Implement
1. Create a branch from the latest `origin/main`: `feature/<short-name>`.
2. Implement the plan:
   - With a plan file, use `superpowers:executing-plans`.
   - Use `superpowers:subagent-driven-development` only when its tasks are truly independent and separate contexts clearly pay off.
   - Use one review mechanism only. Skip the per-task and whole-branch reviews of those skills: Phase E replaces them.
3. Apply Ponytail: make the smallest complete change, with no speculative abstraction.
4. Write the tests together with the code.

## D: Verify
**While you work:**
- Run focused tests, e.g. `./backend/gradlew -p backend :<project>:test --tests <Class>`.
- Build incrementally and keep the Gradle caches.
- Fix compile and test failures yourself.
- Use clean builds and `--no-build-cache` only for a concrete reason, such as a suspected stale output or a lock or verification-metadata change.

**Before the review:**
- Run `./backend/gradlew -p backend build`. That covers:
  - `check`, with the structural checks and buf
  - the tests, including `ArchitectureTest` (`ApplicationModules.verify()`)
- Run the relevant integration tests.
- If dependencies changed, follow "Changing dependencies" in `docs/README.md`.
- On Windows, run git and Gradle inside WSL.

## E: Review (once)
Dispatch `implementation-reviewer` once, and don't pass `model`. Give it:
- the feature, its acceptance criteria and the plan path;
- the baseline commit (the merge base with `origin/main`);
- the applicable ADRs;
- the verification commands you ran and their results.

## F: Remediate (at most 2 rounds)
1. Check each blocking finding against the code. Fix the confirmed ones yourself.
2. Run the regression tests for them, then `build`.
3. Dispatch a new `implementation-reviewer` for a focused re-review. Give it the earlier findings and the changed files.

Leave non-blocking findings and optional improvements unfixed; list them in the pull request.

**Stop and report to the human when:**
- a finding needs an architectural decision, an ADR change, or a destructive or security-sensitive action that needs authorisation;
- verification can't be completed;
- a round makes no progress;
- blocking findings remain after round 2.

## G: GitHub
After the build is green and the review verdict is APPROVED or APPROVED_WITH_NON_BLOCKING_FINDINGS:
1. Commit to the feature branch. End the message with the attribution line from the session.
2. Push the branch and run `gh pr create`. The pull request body is short:
   - what was built
   - the verification results (the commands you ran and their outcomes)
   - the review verdict and any remaining non-blocking findings
   - any open risks
3. Merge only if the trusted external gate enforces ARCHITECTURE-018 and `docs/autonomous-development-policy.md` for the exact reviewed head SHA. A passing path classifier alone is NEVER authorization. Otherwise leave the PR for human merge. If `gh` authentication or permissions are missing, report that; don't work around it.
4. Report the pull request URL and the CI status.

## Records
Don't keep review ledgers for ordinary features. The pull request and its body are the record.

Write things down (in the plan, the pull request, or `docs/open-questions.md`) only when they are:
- needed to reproduce the work;
- an unresolved architectural decision;
- an important finding;
- verification evidence.
