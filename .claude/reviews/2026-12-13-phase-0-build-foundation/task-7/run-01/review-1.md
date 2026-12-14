## Review: Phase 0 Task 7 (Protobuf contract checks)

Scope: `git diff 6267b22`, which is commit 69ed8d5 on `phase-0` with no uncommitted changes besides `?? .claude/`. The commit touches 4 files:
- /home/liqidator/projects/liqidator.net/backend/build.gradle.kts (lines 229-244)
- /home/liqidator/projects/liqidator.net/contracts/integration/proto/buf.yaml (new)
- /home/liqidator/projects/liqidator.net/docs/implementation-gaps.md (line 5)
- /home/liqidator/projects/liqidator.net/docs/licenses/approvals.md (line 11)

### 1. Acceptance criteria
- **Step 1** (buf.yaml uses STANDARD lint and FILE breaking): **PASS.** buf.yaml is v2 with `lint.use: STANDARD` and `breaking.use: FILE`.
- **Step 2** (`verifyProtoContracts` exists, `check` depends on it, and it runs lint plus breaking against `.git#branch=main,subdir=contracts/integration/proto`): **PASS.** See build.gradle.kts:232-244, with `check` wired at line 244. In the full build log, verifyProtoLint, verifyProtoBreaking and verifyProtoContracts all executed.
- **Step 3** (run it; PASS, or lint findings fixed without changing field numbers or names): **PASS, with an accepted exception.**
  - The only finding on the original file is PACKAGE_DIRECTORY_MATCH. I confirmed this by removing `ignore_only`: lint then fails on exactly that one rule.
  - That rule can't be fixed without a FILE-breaking move or package rename, so the executor ignored it for users/v1/users.proto only. Section 7 covers this ruling.
- **Step 4** (changing `user_id = 1` to `= 3` must FAIL from buf breaking): **PASS.** I made the change uncommitted in a clone. `verifyProtoBreaking` failed with exit 100: `users/v1/users.proto:6:1:Previously present field "1" with name "user_id" on message "GetUserRequest" was deleted.` So the check does compare the working tree, including uncommitted edits, against the committed local `main`.
- **Step 5** (implementation-gaps.md updated, then commit): **PASS.** The line 5 update is accurate. Commit 69ed8d5 exists.
- **Done when** (Step 4 fails and `./gradlew build` is green): **PASS.**

### 2. ADR compliance
- **TECHNOLOGY-008** (buf for lint/breaking; backward-compatible field numbers; reserve removed fields): **PASS.**
  - The FILE breaking rules catch renumbered and deleted fields, as the Step 4 probe showed.
  - Lint really does fail on violations. A probe that added `message bad_name { string X = 1; }` produced MESSAGE_PASCAL_CASE and FIELD_LOWER_SNAKE_CASE errors (exit 100).
- **ARCHITECTURE-011** (protobuf compatibility verified on PRs): **PARTIAL, as expected at this stage.** The check is in `build` (build.gradle.kts:244), but CI only arrives in Task 8. A CI-relevant caveat is F1.
- **ARCHITECTURE-010** (revised: license checks on demand, not in build): **PASS.** No license check was added to `build`, and buf has no license gating. The approvals row records the tool as Apache-2.0, which is allowlisted, so it is not an exception (but see F3).
- **TECHNOLOGY-015**: **PASS.** No exception was granted. The buf row says "allowlisted", which follows the Gradle-row precedent and the plan's instruction to add a "Build toolchain: buf, Apache-2.0" entry.
- **TECHNOLOGY-010** (pin reviewed tool versions): **PASS.**
  - The digest `sha256:d81ef436…87ed` is the multi-arch index digest of `docker.io/bufbuild/buf:1.76.0` (checked with `docker buildx imagetools inspect`).
  - `--version` prints 1.76.0.
  - The OCI labels show `licenses=Apache-2.0` and `version=1.76.0`.
- **TECHNOLOGY-002** (all versions in libs.versions.toml): **PARTIAL / defensible.** The image digest lives in build.gradle.kts:231, not the catalog. The catalog already holds non-dependency versions (`java = "25"`), so it could hold the digest too. See F2.

### 3. Spring Modulith
The task doesn't touch any module code. ArchitectureTest ran in the full build: `verify()` plus `detectsAllBoundedContexts` (users, identity, authorization, notifications). Result: 2 tests, 0 failures, 0 errors, 0 skipped. No change to module detection or boundaries.

### 4. DDD boundaries
Not applicable to this change. The contract is untouched (`git diff main -- contracts/` shows only the new buf.yaml). No domain types are exposed in proto.

### 5. Code quality
- The two Exec tasks plus an aggregate task are reasonable, since an Exec runs only one command.
- The read-only mount works, and root in the container with `BUF_CACHE_DIR=/tmp/buf` works.
- The Exec tasks declare no inputs or outputs, so they are never up-to-date and re-run on every build (about 5 s, one `docker run` each; a second run executed again). That's acceptable for a cheap check.
- Failure modes are clear:
  - No docker binary: "A problem occurred starting process 'command 'docker''".
  - Docker daemon unreachable: "failed to connect to the docker API … check if … the daemon is running".
- The `ignore_only` exception is narrow. A second file in another directory with a mismatched package still failed PACKAGE_DIRECTORY_MATCH, plus PACKAGE_SAME_DIRECTORY and related rules.
- buf breaking on a branch that *is* `main` compares main with itself and passes vacuously. That's expected for push-to-main.

### 6. Test verification
- `./backend/gradlew -p backend clean build --no-build-cache` in the real repo: **exit 0**, BUILD SUCCESSFUL, 54 actionable tasks, 54 executed. Tests: 2, all passed.
- Probes, run in a throwaway `git clone` at /tmp/t7probe with a local `main` created from origin/main, each with `--no-daemon`:

| Probe | Exit | Result |
|---|---|---|
| Baseline verifyProtoContracts | 0 | Pass |
| Step 4: field number 1→3 | 1 | verifyProtoBreaking failed (buf exit 100) |
| Lint violation | 1 | Failed |
| Lint without `ignore_only` | 1 | Only PACKAGE_DIRECTORY_MATCH reported |
| Second mismatched file | 1 | Failed (narrowness confirmed) |
| Local `main` deleted, origin/main still present | 1 | `could not clone file:///w/.git … fatal: couldn't find remote ref main`. **Fails closed, does not pass vacuously.** |
| DOCKER_HOST unreachable | 1 | Clear failure |
| docker missing from PATH | 1 | Clear failure |

- Cleanup:
  - The clone and temp files are removed.
  - No containers remain; all runs used `--rm`, and the pre-existing containers are untouched.
  - `git status --porcelain` shows only `?? .claude/`.
  - One idle Gradle 9.9.4 daemon (PID 231809) is still running. It started at 23:55:18, before my build began at about 23:57, and my build reused it. Because I didn't start it, I didn't stop it.

### 7. Findings
| ID | Severity | Blocking | File:line | ADR/criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|
| F1 | MEDIUM | no | backend/build.gradle.kts:240 | ARCHITECTURE-011; plan Task 8 | `branch=main` needs a local `refs/heads/main`. actions/checkout with `fetch-depth: 0` creates only `refs/remotes/origin/main`. The probe with only origin/main failed: "couldn't find remote ref main". It fails closed, but CI in Task 8 will be red. | In Task 8, either create a local main in CI (`git branch main origin/main`) or make the ref configurable (e.g. a Gradle property defaulting to `branch=main`, with `ref=origin/main` in CI). Record it in the Task 8 plan or implementation-gaps. |
| F2 | LOW | no | backend/build.gradle.kts:231 | TECHNOLOGY-002 | The buf image digest is hard-coded in the build script, while the catalog already holds non-library versions (`java = "25"`). The executor's ruling (Docker image, not a Gradle dependency) is defensible. | Optional: move the digest to `[versions] buf-image` in libs.versions.toml so all pinned versions live in one place. |
| F3 | LOW | no | docs/licenses/approvals.md:11 | TECHNOLOGY-015 (traceability) | The row lists the whole Docker image as Apache-2.0. The image is Alpine-based and bundles git 2.54.1, busybox and others, which are GPL-2.0 among others. It is a build-time tool, not distributed, so there's no compliance impact today. | Reword to "buf binary Apache-2.0; image base Alpine (bundles GPL-2.0 git/busybox, build-time only, not distributed)", or have a human confirm. |
| F4 | LOW | no | contracts/integration/proto/buf.yaml:5-8 | TECHNOLOGY-008 | The PACKAGE_DIRECTORY_MATCH exception is narrow (verified) and justified. Moving the file now would be a FILE-breaking change against main, and nothing consumes the contract yet. It is documented in implementation-gaps.md:5. | Before Phase 4 codegen, decide (human) whether to move the file to `liqidator/users/v1/` and accept one breaking change. Track it as a gap item. |

Executor rulings: I agree with all four. The PACKAGE_DIRECTORY_MATCH ruling carries a follow-up (F4), and the digest-location ruling is acceptable but see F2.

### 8. Verdict
APPROVED_WITH_NON_BLOCKING_FINDINGS

Not checked: buf on non-amd64 hosts, and `.git` being a file (git worktree), where the `/w/.git` input would fail.

Main risk: F1. Task 8's CI breaks unless it creates a local `main` or the ref is parameterised.
