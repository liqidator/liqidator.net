## Review: commit 0de856a "Retire dependency license governance and SBOM generation" (phase-0, baseline faab8d7)

**Verdict: CHANGES_REQUIRED.** One blocking finding (F1). The rest of the removal is clean, and I confirmed it by running the build and the probes myself.

**F1, the blocking issue:** `docs/adr/architecture/011-enforced-boundaries.md:10` still has status Accepted, and the plan treats Accepted ADRs as binding (plan:25). That line reads "Verify Modulith structure, Gradle project graph, prohibited BFF edges, protobuf compatibility, HTTP contracts **and licensing** on pull requests." So a binding ADR still requires license checks on pull requests after license governance was retired, and the CI no longer does them.

The executor's search missed it, and so did my first one: a pattern like `licen[cs]e` does not match "licensing".

### 1. Acceptance criteria
| Req | Result | Evidence |
|---|---|---|
| (A) Objective | FAIL (partial) | The tooling, tasks, CI steps, config and docs are all gone. The ARCHITECTURE-011 licensing requirement is still binding (F1). |
| (B) ADRs | FAIL (partial) | ARCHITECTURE-010, TECHNOLOGY-010 and TECHNOLOGY-015 are marked Deprecated with the exact reason sentence, kept in place, and shown as "not binding" in both indexes. ARCHITECTURE-011, which requires license verification, was not identified or amended (F1). TECHNOLOGY-001:13 ("verify vendor patches and licensing") was not assessed (F3). |
| (C) Implementation cleanup | PASS | The jk1 and CycloneDX plugins are removed, along with their catalog entries, the license tasks, `DeclaredPomLicensesOnly`, `config/licenses/*`, `docs/licenses/*`, the CI license and SBOM steps, the root `gradle.lockfile` and the guava constraint. The commons-lang3 constraint stays, and it is still on the locked classpath. No application code changed. |
| (D) Documentation | PARTIAL | docs/README.md, implementation-gaps.md, sources.md and the plan (Goal, Architecture, Tech Stack, Constraints, Review Focus, Task 8, Traceability) are updated. Two gaps remain: ARCHITECTURE-011 (F1) and a few unannotated Task 1 lines (F2). |
| (E1) Gradle build succeeds | PASS | Exit code 0 in the repo, and also from an empty Gradle home in a clone. |
| (E2) Relevant tests run | PASS | ArchitectureTest: 2 tests, 0 failures, 0 errors, 0 skipped. |
| (E3) Spring Modulith checks pass | PASS | `detectsAllBoundedContexts` and `verify` both pass. |
| (E4) License and SBOM tasks no longer required | PASS | `tasks --all` lists no license, CycloneDX or SBOM task. `build.yml` runs only `build`. |
| (E5) No obsolete references | FAIL | ARCHITECTURE-011:10 (F1). Minor: plan:64, 67, 73, 112 (F2). |
| (E6) No unrelated functionality removed | PASS | The structural, lock and proto checks all still run and still fail when they should (section 6). |
| (F) Constraints | PASS | No replacement tooling and no new ADR. The commit was authorised by the human. |
| (G) Agent workflow | PASS | I read CLAUDE.md, implementation-reviewer.md, implementation-fixer.md and review-fix-loop/SKILL.md. None of them mentions licen*, sbom, cyclonedx or allowlist, so no change was needed. |

### 2. ADR compliance
- **ARCHITECTURE-010: PASS.** Deprecated at `010-oss-licenses-sbom.md:3-4`, with the index updated at `architecture/README.md:12`.
- **TECHNOLOGY-010: PASS.** Deprecated at `010-cyclonedx.md:3-4`, with the index updated at `technology/README.md:12`. The ADR covers nothing but SBOM generation, so deprecating it (instead of amending it) is justified.
- **TECHNOLOGY-015: PASS.** Deprecated at `015-license-allowlist.md:3-4`, with the index updated at `technology/README.md:17`. The index title was also corrected to "Dependency License Policy".
- **TECHNOLOGY-006: PASS.** Left unchanged at line 13. I agree with the judgement call: checking the Flyway edition is part of choosing the product, not governance. The owner has not ruled on it yet.
- **TECHNOLOGY-002: PASS.**
  - Catalog-only versions are kept, and plan:29 now cites TECHNOLOGY-002 for plugin pinning.
  - Locking and verification still work: regenerating from an empty home gives a zero diff, and `verifyLocksMatchCatalog` still fails when it should.
- **ARCHITECTURE-011: FAIL.** Line 10 still requires "licensing on pull requests" (F1).
  - The workflow header (`build.yml:1`) and the plan's Traceability row (plan:350) now claim ARCHITECTURE-011 compliance without licensing.
  - Every other item in line 10 is enforced. The exception is HTTP contracts, which are deferred to Phase 4 as before.
- **TECHNOLOGY-008: PASS.** `verifyProtoLint` and `verifyProtoBreaking` run inside `check` (`build.gradle.kts:125-139`). A breaking change fails `verifyProtoBreaking`, which is the task name Task 8 Step 3 expects (plan:328).

### 3. Spring Modulith
- The test detects exactly users, identity, authorization and notifications.
- `ApplicationModules.verify()` passes.
- The commit does not touch any Java or Modulith code.

### 4. DDD boundaries
- No domain, BC or BFF code changed.
- `verifyProjectGraph` and `verifyPackageLayout` both ran green inside `check`.
- The only change near them is a comment, `build.gradle.kts:82`.

### 5. Code quality
- `build.gradle.kts` lost 111 lines. What is left (locking, catalog check, graph and package rules, buf) is coherent, and no imports or helpers were left unused.
- `org.gradle.parallel=true` puts back the value from the initial import (60c3e00). It had only been turned off in 7a12cc6 for the license report. None of the remaining root tasks resolves other projects at execution time: `verifyProjectGraph` only reads declared dependencies, and `resolveAndLockAll` runs per project. The parallel build in the repo and both clone builds were green.
- Side effect on the build classpath: commons-codec went from 1.22.1 to 1.17.1, slf4j-api from 2.0.19 to 1.7.36, and jackson-annotations from 2.22 to 2.21. These are Spring Boot's own plugin versions, which CycloneDX and jk1 had been raising. I know of no advisory against them, but nothing checks them automatically (F4).
- `build.yml` is valid YAML (4 steps, parsed with python yaml). It matches Task 8 Step 1: SHA-pinned actions, `fetch-depth: 0`, a local `main` from `origin/main`, Temurin 25, then `build`.

### 6. Test verification
1. **Repo build:** `./backend/gradlew -p backend clean build --no-build-cache` exited 0, "BUILD SUCCESSFUL in 4s, 41 actionable tasks: 39 executed, 2 up-to-date".
   - `verifyLocksMatchCatalog`, `verifyPackageLayout`, `verifyProjectGraph`, `verifyProtoLint`, `verifyProtoBreaking` and `:apps:core-app:test` all ran.
   - ArchitectureTest: 2 tests, 0 failures, 0 errors, 0 skipped.

The remaining probes ran in a throwaway clone with `main` created from `origin/main`:

2. **Strict empty-home build:** `--gradle-user-home <empty> --no-daemon clean build --no-build-cache` exited 0. The lock files and checksums are complete.
3. **Task list:** `tasks --all` exited 0 and lists no license, cyclone or SBOM task.
4. **Regeneration:** I emptied `<components>`, then ran `--write-verification-metadata sha256 resolveAndLockAll --write-locks build` from a fresh empty home. Exit 0, and `git status` showed no change to any tracked file. So the 210 components and the locks are exact, nothing is stale, and no root `gradle.lockfile` came back.
5. **Catalog downgrade:** setting spring-modulith to 2.1.0 made the build exit 1 at `:verifyLocksMatchCatalog`, listing all 9 lock files. The check still works.
6. **Proto break:** changing `user_id = 1` to `= 3` made `verifyProtoContracts` exit 1 at `:verifyProtoBreaking`.

**Not executed:** an actual GitHub Actions run. There is no remote, and Task 8 Steps 2–3 are still open.

**Cleanup:** the clone, the Gradle homes, my log and my probe script are deleted. I stopped the Gradle daemon and no containers are left. The repo shows only `?? .claude/` on branch `phase-0`, HEAD 0de856a, no refs changed.

### 7. Findings
| ID | Sev | Blocking | File:line | ADR/criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|
| F1 | HIGH | yes | docs/adr/architecture/011-enforced-boundaries.md:10 | (B), (D), (E5); ARCHITECTURE-011 | This Accepted ADR still requires "licensing on pull requests", which contradicts D5 and the CI that was just stripped down. | Amend line 10 to drop "and licensing", and add a dated note giving the D5 reason. Do not deprecate the ADR: its other decisions stay. Mention the amendment in plan D5 (plan:21). |
| F2 | LOW | no | plan:64, 67, 73, 112 | (D) | Task 1 still lists ARCHITECTURE-010 without "(deprecated)". It still names `docs/licenses/approvals.md` under Files and Produces. Its Done-when still says "the JDK row is human-approved". Only Step 6 is marked retired. | Annotate these lines the way Tasks 3, 6 and 7 are annotated. |
| F3 | LOW | no | docs/adr/technology/001-java-lts.md:13 | (B) | "verify vendor patches and licensing" is the same kind of judgement call as TECHNOLOGY-006, but it was not assessed or reported to the owner. | Report it together with the TECHNOLOGY-006 item so the owner can rule on both. No edit is needed if the owner treats it as part of choosing a vendor. |
| F4 | LOW | no | backend/buildscript-gradle.lockfile | (E6) | Removing the plugins lowered commons-codec, slf4j-api and jackson-annotations on the build classpath. No known advisory, and nothing checks build-classpath advisories (implementation-gaps.md:6). | Tell the owner. No code change. |

### 8. Verdict
**CHANGES_REQUIRED.** F1 is the only blocking finding.

**Not checked:** the content of the untracked review ledgers, and any real GitHub Actions run (no remote). I did not read the agent and skill files in full; I searched them for license and SBOM terms and found none.

**Risk:** the fix for F1 edits an Accepted ADR. That falls within the owner's instruction "identify other ADRs requiring … license verification", but the owner may want to confirm the wording.
