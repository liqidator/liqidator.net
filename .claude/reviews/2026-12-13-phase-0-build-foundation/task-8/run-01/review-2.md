## Task 8 review, round 2: CI pipeline (GitHub Actions)

The F1 fix works and introduces no regression. I found nothing that blocks approval. Steps 3-4 and the Done-when stay UNKNOWN because I have no local evidence of a GitHub run; you need to confirm them on GitHub (list in section 1).

**Scope:** `git diff 8f797d2` covers commit faab8d7 plus the uncommitted change to `.github/workflows/build.yml`. Three files are touched: `.github/workflows/build.yml`, `docs/implementation-gaps.md` and `docs/licenses/approvals.md`. All three are in the plan's Files list, and nothing unrelated is changed. The only uncommitted change replaces lines 53-56 of `build.yml` with `if diff …; then echo "no component changes"; fi`.

### 1. Acceptance criteria

| Item | Result | Evidence |
|---|---|---|
| Step 1: workflow (triggers, checkout with fetch-depth 0, Temurin 25, build, licenseGate with continue-on-error, `license-report` artifact, summary, `sbom` artifact) | PASS | build.yml:3-6, 13-15, 18-21, 22, 24-26, 27-37, 38-42, 43-46. Not changed since round 1, which verified the action SHAs, their MIT licenses and the summary jq. |
| Step 2: SBOM diff on pull requests only | PASS | build.yml:47-60. I reproduced it independently, see section 6. With the old text the step exits 1; with the new text it exits 0 and the summary shows the same diff lines. |
| Step 3: positive run | UNKNOWN | No local evidence. |
| Step 4: negative run | UNKNOWN | No local evidence. The license part was simulated in round 1 (licenseGate exit 1, correct summary line). |
| Step 5: docs | PASS | implementation-gaps.md lines 2-3 are updated. Line 11 is stale (F4). |
| Step 6: commit | PASS | faab8d7 has the plan's message. The remediation is not committed yet. |
| Done-when | UNKNOWN | Needs the GitHub confirmation below. |

**What you must confirm on GitHub (after committing and pushing the remediation):**
1. **PR from phase-0 to main:**
   - The `build` job is green, including `verifyProtoBreaking` in Docker.
   - Artifacts `sbom` and `license-report` exist.
   - The summary shows "no license findings" and "main has no SBOM build yet; no comparison". `main` is the bare scaffold (60c3e00), so the diff the plan expects cannot appear yet.
2. **Throwaway PR from test/mariadb** (mariadb added, re-locked, verification metadata updated):
   - The job is green.
   - The summary lists `mariadb-java-client` as a license finding and shows "licenseGate: failure".
   - The `license-report` artifact contains it.
   - Close the PR without merging.
3. **Optional:** once phase-0 is merged, a dependency-changing PR shows the purl diff and stays green. I simulated this locally; it has not run on GitHub.

### 2. ADR compliance

| ADR | Status | Evidence |
|---|---|---|
| ARCHITECTURE-010 (revised) | PASS (static) | build.yml:23-26: the report is generated and does not block. build.yml:27-42: evidence is kept with `if: always()`. build.yml:53-56: the SBOM step no longer blocks. Open, deferred: F3 (decision on automated enforcement tests). |
| ARCHITECTURE-011 | PASS (static) | build.yml:4,22: on `pull_request`, `build` runs verifyProjectGraph, verifyPackageLayout, the Modulith test and verifyProtoContracts. A real run is UNKNOWN. |
| TECHNOLOGY-010 | PASS (static) | Artifact: build.yml:43-46. Comparison: build.yml:47-60. Actions are pinned by SHA. Open, deferred: F5, F7, F9. |
| TECHNOLOGY-015 | PARTIAL | The action rows at approvals.md:12-14 are correct. approvals.md:11 still holds the agent's classification in the human-only column (F2). |
| TECHNOLOGY-008 | PASS (static) | build.yml:16-17 creates a local `main`. `verifyProtoBreaking` ran in my clean build. F6 is accepted. |

### 3. Spring Modulith

No Modulith code changed. `net.liqidator.app.core.ArchitectureTest` passed 2 of 2 in the clean build; it includes the module-detection and `verify()` tests.

### 4. DDD boundaries

Not affected: the change touches only CI and docs.

### 5. Code quality

- **The fix is minimal and correct.** `if diff …; then` keeps the diff output and the "no component changes" message.
- **Masking check:**
  - A `git worktree add` failure still fails the step (`-e`, first command).
  - A failing base `cyclonedxBom` was already masked before the fix (F7, unchanged).
  - What the fix newly turns green, where it used to be red, is diff exit 2 and jq failures. jq runs inside process substitution, so its exit status was never checked. A missing or invalid bom.json therefore shows every component as added or removed, and the job stays green (F9).
  - In practice the head bom always exists here: the step runs only after the build succeeded, and it has no `if: always()`. The risk is low and limited to a misleading summary.
- **No other changes** since round 1.

### 6. Test verification (all run in WSL)

| Command | Exit | Result |
|---|---|---|
| `./backend/gradlew -p backend clean build --no-build-cache` | 0 | BUILD SUCCESSFUL, 54 actionable tasks, all executed. Included verifyPackageLayout, verifyProjectGraph, verifyProtoLint, verifyProtoBreaking, verifyProtoContracts and the cyclonedx tasks. Tests: ArchitectureTest 2 run, 0 failures, 0 errors, 0 skipped. No other test results. |
| Simulation in a throwaway clone (`/tmp/t8r2`) | — | Setup: clone detached at faab8d7, working-tree `build.yml` copied in, clone's `origin/main` set to faab8d7 so the base worktree has an SBOM build, head `cyclonedxBom` exit 0. The step script was extracted from the YAML and run with `bash --noprofile --norc -eo pipefail`. |
| Old step text, head bom with the mariadb purl added | 1 | Summary: `50a51 > pkg:maven/org.mariadb.jdbc/mariadb-java-client@3.5.11?type=jar`. Confirms F1 existed. |
| New step text, same input | 0 | Same diff lines in the summary. |
| New step text, identical BOMs | 0 | Summary: "no component changes". |
| New step text, head bom missing | 0 | Summary lists all 100 base components as removed (F9). |
| Invalid JSON (bash semantics check) | 0 | jq parse error goes to stderr; the diff shows the component as removed (F9). |

- **Head bom variant:** I used a jq-modified head bom instead of a real mariadb re-lock. The step reads only purls, so this is equivalent for testing the step logic.
- **Not run:** GitHub Actions itself.
- **Cleanup:**
  - Gradle daemon stopped; clone and worktree deleted (`/tmp/t8r2` is gone).
  - I started no containers; the only ones listed exited 6+ days ago.
  - `git status --porcelain` shows exactly ` M .github/workflows/build.yml` and `?? .claude/`. The `build.yml` sha256 is unchanged (48fdba22…262b5).
  - Branch is `test/mariadb` at faab8d7. Refs are unchanged: main 60c3e00, phase-0 faab8d7, origin/main 60c3e00, origin/phase-0 faab8d7.
  - `git worktree list` shows only the main worktree.
- **Leftover:** a helper script remains at `C:\Users\pavol\AppData\Local\Temp\claude\s\907464246443\scratchpad\t8r2.sh` (scratchpad, outside the repo).

### 7. Findings

| ID | Sev | Blocking | Status | File:line | ADR / criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|---|
| F1 | HIGH | no (was yes) | RESOLVED | .github/workflows/build.yml:53-56 | Step 2, ARCH-010 §2, TECH-010 | Old text exits 1; new text exits 0 with the same diff, and identical BOMs give "no component changes", exit 0 (section 6). | Commit the remediation, then confirm on GitHub. |
| F2 | MEDIUM | no | UNRESOLVED (deferred) | docs/licenses/approvals.md:11 | TECH-015 | The "approved by" cell still reads "…base image noted, not distributed". | Change it to "review required (human)" or have the human approve. |
| F3 | LOW | no | UNRESOLVED (deferred) | docs/implementation-gaps.md; progress.md | Task 6 F14 | No decision recorded. | Record the decision, e.g. Phase 7. |
| F4 | LOW | no | UNRESOLVED (deferred) | docs/implementation-gaps.md:11 | Step 5 | Still says "there is no GitHub remote", but `origin` exists. | Reword. |
| F5 | LOW | no | UNRESOLVED (deferred) | build.yml:11, 21 | TECH-010 | `ubuntu-latest` and `'25'` still float. | Pin them or document it. |
| F6 | LOW | no | UNRESOLVED (accepted) | build.yml:17 | TECH-008 | On push to main, buf compares main with itself. | Document it. |
| F7 | LOW | no | UNRESOLVED (deferred) | build.yml:52, 58 | TECH-010 | A failing base `cyclonedxBom` is still reported as "no SBOM build yet". | Report the base build failure separately. |
| F8 | LOW | no | UNRESOLVED (deferred) | build.yml:13-15 | Security hygiene | `persist-credentials` is still the default. | Add `persist-credentials: false`. |
| F9 | LOW | no | NEW | build.yml:53-54 | TECH-010 | jq inside process substitution has no exit check. Since the fix, a missing or invalid bom.json gives exit 0 and a summary showing every component as added or removed (reproduced). Unlikely in CI, since the head bom exists after a successful build. | Optional: check `jq -e . file >/dev/null` for both BOMs before the diff and print an error line otherwise. Can be combined with F7. |

No REGRESSED items.

### 8. Verdict

APPROVED_WITH_NON_BLOCKING_FINDINGS

The verdict covers the static review and the local simulation only. Steps 3-4 and the Done-when stay UNKNOWN until you confirm the GitHub runs listed in section 1.

I did not check runner-only behaviour: Docker and buf on hosted runners, artifact upload, and summary rendering. Risk: the remediation is still uncommitted, so the pushed phase-0 (faab8d7) still contains F1.
