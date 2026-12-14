## Task 8 review: CI pipeline (GitHub Actions)

**Scope:** `git diff 8f797d2` is commit faab8d7 only. It touches three files, all in the plan's Files list, and nothing unrelated:
- `.github/workflows/build.yml` (new, 58 lines)
- `docs/implementation-gaps.md`
- `docs/licenses/approvals.md`

The working tree shows only `?? .claude/`. `backend/gradlew` is mode 100755 in git, so it is executable.

**Main result:** the SBOM comparison step fails the job whenever the components differ. I reproduced this under the runner's default shell (`bash --noprofile --norc -eo pipefail`). It is hidden today only because `main` is the bare scaffold and the step takes the "no comparison" branch.

### 1. Acceptance criteria

| Item | Result | Evidence |
|---|---|---|
| Step 1: triggers, checkout with fetch-depth 0, Temurin 25, build, licenseGate with continue-on-error, `license-report` artifact, summary, `sbom` artifact | PASS | build.yml:3-6, 13-15, 18-21, 22, 24-26, 27-37, 38-42, 43-46. The pinned action SHAs match the tags exactly (`git ls-remote`: checkout v7.0.1 = 3d3c42e…, setup-java v6.3.0 = d1374f8…, upload-artifact v7.0.2 = cf430e0…; lightweight tags). The LICENSE file at each SHA is MIT (fetched from raw.githubusercontent). The artifact path `backend/build/reports/cyclonedx/bom.json` exists after build. The summary uses the right JSON fields: a simulated mariadb run produced `{"moduleName":"org.mariadb.jdbc:mariadb-java-client","moduleVersion":"3.5.11","moduleLicense":"LGPL-2.1-or-later"}`, and the step's jq turns it into `- org.mariadb.jdbc:mariadb-java-client:3.5.11 LGPL-2.1-or-later`. |
| Step 2: SBOM diff, pull requests only | FAIL | build.yml:53-54. When `diff` exits 1 (components differ), the `{…} >> $GITHUB_STEP_SUMMARY` group is the script's last command, so the step exits 1 and the job goes red. Reproduced: base worktree at faab8d7, head with mariadb added → summary showed `> pkg:maven/org.mariadb.jdbc/mariadb-java-client@3.5.11?type=jar` and `step_exit=1`. It is latent today because the scaffold `main` has no gradlew. See F1. |
| Step 3: positive run | UNKNOWN | No local evidence; I cannot see the private repo's runs. |
| Step 4: negative run | UNKNOWN | Same. Locally, the license part works (licenseGate=1, summary line correct). |
| Step 5: implementation-gaps.md | PASS, with a stale line | Lines 2-3 are updated. Line 11 still says "there is no GitHub remote", which is no longer true (F4). |
| Step 6: commit | PASS | faab8d7 has the plan's message. |
| Done-when | UNKNOWN | Must be confirmed by a human on GitHub, see below. |

**What you need to confirm on GitHub:**
1. **PR phase-0 → main:**
   - The `build` job is green, including `verifyProtoBreaking` (buf in Docker against the local `main` created by line 17).
   - Artifacts `sbom` and `license-report` exist.
   - The summary shows "no license findings" and "main has no SBOM build yet; no comparison". The plan expected an SBOM diff here; the scaffold `main` cannot produce one.
2. **Throwaway PR from `test/mariadb`** (after adding the mariadb `testImplementation`, re-locking and updating verification metadata):
   - The job is green.
   - The summary lists `mariadb-java-client:3.5.11 LGPL-2.1-or-later` and "licenseGate: failure".
   - The `license-report` artifact's `dependencies-without-allowed-license.json` contains it.
   - Close the PR without merging.
3. **Important:** a green Step 4 against the scaffold `main` does **not** prove the SBOM step works. Once phase-0 is on `main`, that same PR would turn red because of F1.

### 2. ADR compliance

| ADR | Status | Evidence |
|---|---|---|
| ARCHITECTURE-010 (revised) | PARTIAL | build.yml:24-42: the report is generated, does not block, and evidence is uploaded even on failure (`if: always()`). But build.yml:53-54 (F1) will block ordinary PRs that change dependencies once `main` has the SBOM build, against §2 "do not block ordinary development builds". The "Automated tests verify enforcement behavior" item (Task 6 F14) was not decided (F3). |
| ARCHITECTURE-011 | PASS (static) | build.yml:4 `pull_request` runs build (verifyProjectGraph, verifyPackageLayout, Modulith test, verifyProtoContracts). A real run is UNKNOWN. |
| TECHNOLOGY-010 | PARTIAL | `sbom` artifact: build.yml:43-46. The comparison is broken (F1). Actions are pinned by verified SHA. Not pinned: `ubuntu-latest` and setup-java `'25'` (resolves the latest 25.x rather than the approved 25.0.5.1+2) (F5). |
| TECHNOLOGY-015 | PARTIAL | approvals.md rows for the actions are correct (MIT verified). The rewritten buf row writes the agent's own classification of the GPL-2.0 Alpine tools ("base image noted, not distributed") into the "approved by" column (F2). |
| TECHNOLOGY-008 | PASS (static) | Task 7 F1 is resolved at build.yml:16-17. Locally, `verifyProtoBreaking` ran in the clean build. On push to `main`, buf compares `main` with itself, so the check does nothing there (F6, accepted). |

### 3. Spring Modulith

No Modulith code was changed. `net.liqidator.app.core.ArchitectureTest` passes (2 tests, 0 failures) in the clean build, which includes the module-detection and `verify()` tests from Task 1.

### 4. DDD boundaries

Not affected: the change is CI and docs only.

### 5. Code quality

- Expressions are safe: only `steps.license.outcome` is interpolated, and it can only hold fixed values.
- `permissions: contents: read` is good.
- No third-party actions are used, as Step 2 requires.
- Process substitution works under bash.
- The `if: always()` summary and license-upload steps behave sensibly when the build fails (the summary prints "report missing (outcome: skipped)"; upload-artifact only warns when the path is missing).
- Task 6 F13: there is no `cache:` and no `GRADLE_RO_DEP_CACHE`, so the POMs come from `~/.gradle/caches/modules-2` and the docs statement is accurate. If `setup-java cache: gradle` is added later, it restores into that same directory, so it would also be safe.
- Minor: a failed base `cyclonedxBom` is reported as "main has no SBOM build yet", which hides real failures (F7). checkout keeps its default `persist-credentials` (a read-only token in `.git/config`, mounted into the buf container) (F8).

### 6. Test verification

All commands ran inside WSL.

| Command | Exit | Result |
|---|---|---|
| `./backend/gradlew -p backend clean build --no-build-cache` | 0 | BUILD SUCCESSFUL, 54 tasks executed, including verifyProjectGraph, verifyPackageLayout, verifyProtoLint, verifyProtoBreaking and cyclonedx. Tests: ArchitectureTest 2/2 passed, 0 failures/errors/skipped. The other test tasks had no sources. |
| `./backend/gradlew -p backend licenseGate` | 0 | Report has an empty `dependenciesWithoutAllowedLicenses`. |
| Simulation in a throwaway clone (/tmp, deleted) | — | mariadb `testImplementation` plus `--write-locks --dependency-verification lenient`: licenseGate exit 1, JSON and summary line as above. The workflow's SBOM step, run with `bash -eo pipefail` against a base that has an SBOM build, exited 1 (F1). |
| bash semantics check | — | `{ if …; then diff … && echo …; fi; } >> f` exits 1 when there are differences and 0 when there are none. |
| `git ls-remote` for the three actions, plus LICENSE fetch at each SHA | — | SHAs match the tags; all three are MIT. |

Not run: GitHub Actions itself (private repo, no `act`).

**Cleanup:**
- I stopped the Gradle daemon.
- No containers remain; buf runs with `--rm`, and the listed exited containers are older than this review.
- The clone and the `/tmp/base` worktree are deleted.
- `git status --porcelain` shows only `?? .claude/`, the branch is `test/mariadb`, and all refs are unchanged.

### 7. Findings

| ID | Severity | Blocking | File:line | ADR / criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|
| F1 | HIGH | yes | .github/workflows/build.yml:53-54 | Step 2/3/4 ("job stays green"), ARCHITECTURE-010 §2, TECHNOLOGY-010 | `diff … && echo "no component changes"` is the last command of the step script. When it exits 1 (or 2 if a bom is missing), the step and job fail. Reproduced with `step_exit=1` while the summary correctly showed the mariadb line. Latent until `main` contains phase-0; after that every PR that changes dependencies goes red. | Make the step not fail on differences, e.g. `if diff … ; then echo "no component changes"; fi`, or `diff … || true`. Then re-simulate with a base that has an SBOM build. |
| F2 | MEDIUM | no (human confirmation needed) | docs/licenses/approvals.md:11 | TECHNOLOGY-015, ARCHITECTURE-010 §5, Global Constraint "Agents never add license approvals" | GPL-2.0 (not allowlisted) Alpine tools are recorded with "base image noted, not distributed" in the human-only "approved by" column. That is an agent classification decision; by analogy, Temurin's GPL-2.0-CE toolchain row got explicit human approval. | Put "review required (human)" in that cell or move the note to the license column; let the human approve or reject the base image. |
| F3 | LOW | no | docs/implementation-gaps.md (no entry); progress.md (no ruling) | Task 6 F14, ARCHITECTURE-010 / TECHNOLOGY-015 Verification ("automated tests verify enforcement") | The brief said to decide F14 in Task 8 or Phase 7. No decision is recorded anywhere. | Record the decision (e.g. Phase 7 together with the release gate) in implementation-gaps.md and the progress file. |
| F4 | LOW | no | docs/implementation-gaps.md:11 | Step 5 / docs accuracy | "there is no GitHub remote" is now false (`origin` exists; `main` and `phase-0` are pushed). | Reword to "has not run yet / awaiting first PR run", and update after Steps 3-4. |
| F5 | LOW | no | .github/workflows/build.yml:11, 21 | TECHNOLOGY-010 ("pin reviewed versions"), approvals.md:9 | `ubuntu-latest` and `java-version: '25'` float. The approvals row records Temurin 25.0.5.1+2. | Pin `java-version` to the approved patch, or note in the gaps doc that CI uses the latest 25.x. Consider pinning the runner image. |
| F6 | LOW | no | .github/workflows/build.yml:17 | TECHNOLOGY-008 | On push to `main`, checkout already creates the local `main` at HEAD, so `buf breaking` compares main with itself. On PRs the check works. | Accept and document; no change needed if PR checks are required before merge. |
| F7 | LOW | no | .github/workflows/build.yml:52, 56 | TECHNOLOGY-010 | A failing base `cyclonedxBom` (e.g. verification failure) is reported as "main has no SBOM build yet", which hides real errors. | Message only on `! -x gradlew`; report a build failure separately. |
| F8 | LOW | no | .github/workflows/build.yml:13-15 | Security hygiene | The default `persist-credentials: true` leaves the token in `.git/config`, which is mounted into the third-party buf image. Low impact with `contents: read`. | Add `persist-credentials: false` (fetch-depth 0 already fetched everything). |

Prior deferred items:
- Task 7 F1: resolved (line 17).
- Task 7 F3: addressed, but see F2.
- Task 6 F13: resolved (no read-only cache, documented).
- Task 6 F14: open (F3).

### 8. Verdict

CHANGES_REQUIRED

F1 is the blocking finding: the SBOM diff step fails the job whenever components change. Once phase-0 is merged, this will block PRs that change dependencies, against ARCHITECTURE-010 §2 and the Task 8 Done-when. Steps 3-4 and Done-when also remain UNKNOWN until the human confirms the runs on GitHub as listed above.

I did not check runner-only behaviour I could not simulate: Docker or buf on GitHub-hosted runners, artifact upload, or the job summary rendering.
