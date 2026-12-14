---
name: review-fix-loop
description: Review a completed implementation task with implementation-reviewer, fix confirmed blocking findings with implementation-fixer, and re-review, for at most 3 remediation rounds. Ends with READY_FOR_APPROVAL, CHANGES_REQUIRED or BLOCKED for the human to decide. Never commits, merges, pushes, approves or starts the next task.
argument-hint: "<task number> [plan file] [baseline commit]"
disable-model-invocation: true
---

# Review-fix loop

You, the main session, orchestrate. Agents do the work:
- `implementation-reviewer` audits and is read-only.
- `implementation-fixer` edits.

Neither agent has the Agent or Skill tool, so nothing below can recurse. Only you dispatch, and only in the order given here.

**Model selection belongs to the agents.** Each agent's frontmatter sets its model: reviewer `opus`, fixer `sonnet`. Never pass `model` to the Agent tool here.

**Every review is a fresh context.** Each review or fix is a new Agent call. Never use SendMessage to continue an earlier reviewer or fixer.

**One agent at a time.** Agents run in the background. Wait for each completion notification before the next step. Never run the reviewer and the fixer at the same time.

Reuse, don't duplicate:
- **superpowers:receiving-code-review:** apply it in Step 3. Judge each finding before authorizing a fix.
- **superpowers:systematic-debugging** and **superpowers:test-driven-development:** the fixer's definition already applies both. Name them in the fixer prompt.
- **superpowers:verification-before-completion:** applies to your final verdict. Evidence comes from commands you ran yourself, never from an agent's claim.

## Hard rules (binding on you and on both agents)

- No `git commit`, `merge`, `push`, `rebase`, `reset`, `stash`, `checkout`/`switch` of another branch, and no `clean`. Changes stay uncommitted for the human.
- Never work on `main`/`master`. If the current branch is one of them, stop with BLOCKED.
- Never modify accepted ADRs, the implementation plan or its scope.
- Never weaken Spring Modulith verification, the build's structural checks or tests.
- Never delete unrelated files.
- No destructive database operations.
- Never approve the task, never mark it done in the plan, never start the next task.
- CLAUDE.md is binding. BC creation and BC-to-microservice extraction are HUMAN ONLY. A finding that needs either is BLOCKED.
- An undocumented assumption is not a decision. A fix that needs a new architectural decision is BLOCKED and goes to the user.

## Ledger

Directory: `.claude/reviews/<plan-basename>/task-<N>/run-<NN>/`.
- `<NN>` is the next free two-digit number. Create the directory, and never write into an earlier run.
- Files: `ledger.md`, `review-<k>.md` (the reviewer's report, verbatim), `fix-<k>.md` (the fixer's report, verbatim), and `verify-<k>.log` (your own test run).
- The reviewer can't write files, so you save every report.

`ledger.md` holds:

```
# Review ledger: <plan file>, Task <N>, run <NN>
Baseline: <sha>   Branch: <branch>   Started: <date>
Pre-existing changes (not part of the task): <git status --porcelain, or "none">
Guard: HEAD=<sha> refs=<sha1 of `git for-each-ref`>
Round: <k>/3

| ID | Severity | Blocking | Status | Round found | Correction (files) | Evidence |
|----|----------|----------|--------|-------------|--------------------|----------|

Remaining blockers: <list or none>
Final verdict: <READY_FOR_APPROVAL | CHANGES_REQUIRED | BLOCKED>, <reason>
```

Finding status:

| Status | Set by |
|---|---|
| OPEN | reviewer raised it |
| AUTHORIZED | you passed it to the fixer |
| FIXED_CLAIMED | the fixer says fixed |
| RESOLVED | a later reviewer confirmed it, and your test run is green |
| UNRESOLVED | the re-review found it still present |
| DEFERRED | non-blocking finding |
| ESCALATED | needs a human decision |
| REJECTED | you judged it wrong; give the evidence |

Update the ledger after every step.

## Step 1: Scope

1. **Task.** It comes from the argument. With no argument, use the last task that has a `Task <N>: complete` line in `.superpowers/sdd/*/progress.md` and confirm it with the user.
2. **Plan file.** Use the argument, otherwise the plan named on the first line of that progress ledger. Read the task's brief:
   - its steps
   - its `Expected:` lines
   - its "Done when" clause
   - the ADRs it names
   - the plan's Global Constraints
3. **ADRs.** Read CLAUDE.md, `docs/README.md` and every ADR the task names, plus any ADR whose subject the diff touches.
4. **Baseline.** Use the argument, otherwise the `base` that `task-start` recorded, otherwise the parent of the task's first commit. State which one you used. If you can't establish it, stop with BLOCKED.
5. **Before anything changes, record:**
   - `git status --porcelain`
   - the branch
   - `git rev-parse HEAD`
   - a hash of `git for-each-ref`

   Unrelated changes already present are listed and left alone. If they overlap the task's files, stop with BLOCKED.
6. **Test command.** Use the one the brief names for the whole task. If it names none, use the project's full build. For this repo that's `./backend/gradlew -p backend clean build --no-build-cache`, which includes `ArchitectureTest`, i.e. `ApplicationModules.verify()`. On Windows, if git or Gradle refuse the WSL path, run them inside WSL.
7. **Rulings.** Collect the task's `Ruling:` lines from the progress ledger. The reviewer weighs them, and they bind no one.

## Step 2: Independent review

Dispatch `implementation-reviewer` with this prompt, filled in:

```
Review Task <N> of <plan file>. Baseline <sha>; review `git diff <sha>` (committed and uncommitted)
plus the files it touches. Not part of the task: <pre-existing changes>. Applicable ADRs: <list>.
Executor rulings to weigh (not binding): <lines>. <Only from round 2 on: prior findings table with
IDs; for each, report RESOLVED / UNRESOLVED / REGRESSED with evidence; focus on the files changed
since the previous review, but judge the whole task.>
Do not modify files, commit, push, or invoke other agents or the `claude` CLI. Run the test command
`<cmd>` yourself and report its real result.
Report, in this order:
1. Acceptance criteria: each step / Expected / Done-when -> PASS|FAIL|UNKNOWN, evidence.
2. ADR compliance: each ADR -> PASS|FAIL|PARTIAL|UNKNOWN|NOT_APPLICABLE, file:line evidence.
3. Spring Modulith compliance (module detection, boundaries, verify() result).
4. DDD boundary compliance.
5. Code quality findings.
6. Test verification: commands run, exit codes, counts.
7. Findings table: ID (keep prior IDs; new ones continue the numbering), severity
   CRITICAL|HIGH|MEDIUM|LOW, blocking yes|no, file:line, ADR/criterion, evidence, required correction.
8. Verdict, exactly one: APPROVED | APPROVED_WITH_NON_BLOCKING_FINDINGS | CHANGES_REQUIRED | BLOCKED_UNVERIFIED.
   CHANGES_REQUIRED only with at least one blocking finding; BLOCKED_UNVERIFIED when the review
   or the tests could not be completed.
```

Afterwards:
- Save the report to `review-<k>.md`.
- Run the guard check: HEAD, branch and the refs hash must be unchanged. The working tree must be unchanged too, since a reviewer never edits.

On any difference, stop with BLOCKED and report what changed. Don't undo it.

A report missing the verdict or the findings table counts as BLOCKED_UNVERIFIED.

## Step 3: Evaluate

Act on the verdict:

| Verdict | What you do |
|---|---|
| APPROVED | Go to Step 7. |
| APPROVED_WITH_NON_BLOCKING_FINDINGS | Set every finding to DEFERRED, then go to Step 7. |
| BLOCKED_UNVERIFIED | Final verdict BLOCKED. Ask the human what's missing. |
| CHANGES_REQUIRED | Follow the per-finding rules below. |

For CHANGES_REQUIRED, apply receiving-code-review to each blocking finding.
- **Verify it against the code.** Is it real, and is it in scope? If you find it wrong, mark it REJECTED with your evidence; it isn't fixed.
- **Escalate if the fix needs any of these** (status ESCALATED):
  - an ADR change, a new decision or a scope change
  - BC creation or extraction
  - a security-sensitive change
  - a destructive operation
- If anything is ESCALATED, the final verdict is BLOCKED. Ask the user, and don't fix the rest yet.
- Non-blocking findings and optional improvements become DEFERRED and are never authorized.
- The remaining confirmed blocking findings become AUTHORIZED.

## Step 4: Remediation

Dispatch `implementation-fixer` with:
- the task brief
- the applicable ADRs (paths)
- the baseline
- the pre-existing changes it must not touch
- the full text of the latest review
- the AUTHORIZED IDs, each with its required correction
- the previous rounds' fixer reports and what the re-review said about them

Add this text to the prompt:

```
Fix ONLY these IDs: <ids>. Everything else is out of scope. Use superpowers:systematic-debugging for
root cause and superpowers:test-driven-development: a regression test that fails before the fix
where the finding is testable. Minimal change; preserve module and BC boundaries. Do not commit,
stash, push, switch branches, edit ADRs or the plan, weaken or delete tests, or invoke other agents
or the `claude` CLI. Run <cmd> and report actual output. Return your remediation report with status
per ID: FIXED | NOT_REPRODUCIBLE | BLOCKED | DEFERRED | OUT_OF_SCOPE.
```

Afterwards:
1. Save the report to `fix-<k>.md`.
2. **Guard.** HEAD, branch and the refs hash must be unchanged. Run `git diff --stat <baseline>`. A file outside the task's scope, or any pre-existing unrelated change that was modified, means BLOCKED.
3. **Your own check.** Run the test command yourself, with output in `verify-<k>.log`. Record its exit code and the test counts, whatever the fixer reported.
4. **Statuses.** Fixer FIXED → FIXED_CLAIMED. Fixer BLOCKED → ESCALATED, so the final verdict is BLOCKED.

## Step 5: Re-review

Dispatch a new `implementation-reviewer`, which is Step 2 with round `k+1`.

The fixer's report goes in only as a list of what it changed. Its claims are what the reviewer checks, not evidence.

Apply the reviewer's results:
- **RESOLVED:** keep it only if your Step 4 test run was green.
- **UNRESOLVED or REGRESSED:** the finding goes back to OPEN.
- **New findings:** they enter the table.

## Step 6: Repeat or stop

Go back to Step 3 while blocking findings remain and fewer than 3 remediation rounds have run.

**Stop early with BLOCKED when:**
- the same ID stays UNRESOLVED after two fix attempts, meaning the same root cause keeps failing
- the blocking count did not drop since the last round, so there's no progress
- anything was ESCALATED
- verification can't be run

**After round 3 with blockers left, the verdict is CHANGES_REQUIRED.** Never run a 4th round, and never loop without counting rounds.

## Step 7: Final verdict

READY_FOR_APPROVAL requires all of the following, each with evidence from this run:
- The last review's verdict is APPROVED or APPROVED_WITH_NON_BLOCKING_FINDINGS, every acceptance criterion PASS, and every applicable ADR PASS or NOT_APPLICABLE.
- No finding is OPEN, AUTHORIZED, FIXED_CLAIMED, UNRESOLVED or ESCALATED.
- Your own run of the test command, done after the last change, exited 0, and Spring Modulith verification ran in it where applicable. If no fix happened, run it now.

Otherwise the verdict is CHANGES_REQUIRED (blockers remain) or BLOCKED (any stop condition). Write it to the ledger.

Report to the user:
1. The final verdict.
2. The number of remediation rounds.
3. Findings resolved, by ID.
4. Remaining findings, both blocking and deferred.
5. Changed files (`git diff --stat <baseline>` plus the uncommitted list).
6. Tests run, with real results: the reviewer's and yours.
7. ADR compliance status per ADR.
8. Spring Modulith status.
9. Your recommendation and the ledger path.

Changes stay uncommitted. Approving, committing and starting the next task are the human's call: end by asking for that decision, and stop.
