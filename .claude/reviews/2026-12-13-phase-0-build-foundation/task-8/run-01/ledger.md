# Review ledger: docs/superpowers/plans/2026-12-13-phase-0-build-foundation.md, Task 8, run 01
Baseline: 8f797d2 (task-start base)   Branch: test/mariadb   Started: 2026-12-14
Pre-existing changes (not part of the task): ?? .claude/
Guard: HEAD=faab8d7aa1e019f54db9ed02846f8ae86b63b357 refs=f9e1d27d0ea068bbdcd6f1c4494867101c620247
Round: 1/3 (remediation of F1)
Test command: ./backend/gradlew -p backend clean build --no-build-cache
Note: at loop start the human had added origin (private GitHub repo), pushed main and phase-0 (both at local SHAs) and created local branch test/mariadb at faab8d7 (checked out). Workflow runs on GitHub are not visible to the agents (private repo, no gh/auth). Branch test/mariadb is not main/master, so the loop proceeds; review subject is git diff 8f797d2..faab8d7.

| ID | Severity | Blocking | Status | Round found | Correction (files) | Evidence |
|----|----------|----------|--------|-------------|--------------------|----------|
| F1 | HIGH | yes | RESOLVED (review 2 reproduced old exit 1 / new exit 0; own verify-1 green) | 1 | .github/workflows/build.yml | SBOM diff step exits 1 when components differ (last command of the step); orchestrator reproduced exit 1 under bash -eo pipefail |
| F2 | MEDIUM | no | DEFERRED (human attention: agent wrote a classification into the "approved by" column for the buf Alpine base image) | 1 | - | approvals.md:11 |
| F3 | LOW | no | DEFERRED | 1 | - | Task 6 F14 (automated license-enforcement tests) not decided/recorded |
| F4 | LOW | no | DEFERRED | 1 | - | gaps line says no GitHub remote; now false |
| F5 | LOW | no | DEFERRED | 1 | - | ubuntu-latest and java-version 25 float vs approved 25.0.5.1+2 |
| F6 | LOW | no | DEFERRED | 1 | - | push to main: buf compares main with itself |
| F7 | LOW | no | DEFERRED | 1 | - | failed base cyclonedxBom reported as "no SBOM build yet" |
| F8 | LOW | no | DEFERRED | 1 | - | persist-credentials default leaves token in .git/config mounted into buf container |
| F9 | LOW | no | DEFERRED | 2 | - | jq in process substitution unchecked: missing/invalid bom.json gives exit 0 and a misleading diff (combine with F7) |

Review 1 (review-1.md): CHANGES_REQUIRED (F1). Steps 3-4 and Done-when UNKNOWN (private repo). ADRs: ARCH-010 PARTIAL, ARCH-011 PASS (static), TECH-010 PARTIAL, TECH-015 PARTIAL, TECH-008 PASS (static). Reviewer clean build exit 0, ArchitectureTest 2/2.
Guard after review 1: unchanged.
Fix 1 (fix-1.md): F1 FIXED claimed; only .github/workflows/build.yml modified (uncommitted).
Guard after fix 1: HEAD/branch/refs unchanged; worktrees: only main; no daemon.
verify-1.log: own clean build exit 0, ArchitectureTest ran. Own check of the new step under bash --noprofile --norc -eo pipefail with synthetic BOMs: differences -> exit 0 and diff lines in summary; identical -> exit 0 "no component changes".
Review 2 (review-2.md): APPROVED_WITH_NON_BLOCKING_FINDINGS; F1 RESOLVED; new F9 LOW. Steps 3-4 and Done-when UNKNOWN (private GitHub repo). ADRs: ARCH-010 PASS (static), ARCH-011 PASS (static), TECH-010 PASS (static), TECH-008 PASS (static), TECH-015 PARTIAL (F2). Reviewer clean build exit 0, ArchitectureTest 2/2.
Guard after review 2: unchanged.
Remaining blockers: none from review; Done-when unverified
Final verdict: BLOCKED, human needed: Steps 3-4 / Done-when need GitHub runs (private repo) and TECHNOLOGY-015 PARTIAL (F2: buf base image row needs human approval or rejection). 1 remediation round; own clean build exit 0 after the fix (verify-1). Remediation uncommitted on branch test/mariadb.
