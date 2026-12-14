Task 4 review (Phase 0 plan, "Structural rules"), commit eb629fd against baseline ef04297

**Verdict: APPROVED_WITH_NON_BLOCKING_FINDINGS.** Every Done-when step behaves as the plan expects, the clean build is green, and the working tree is back to `?? .claude/` only. The most important finding is F1: the package check only looks at file paths, so a file with the wrong `package` line still passes.

**Scope.** `git diff ef04297` touches exactly two files, both listed in the plan: `backend/build.gradle.kts` (+54 lines, lines 71-123) and `docs/implementation-gaps.md` (+1 line). There are no uncommitted changes outside `.claude/`, and the commit message matches Step 9.

## 1. Acceptance criteria

Steps 3, 4 and 6 were re-run by me against the committed code, temporarily changing files and reverting each change.

- **Step 1 (gap exists before the change): PASS by inspection.** The baseline `build.gradle.kts` had no project-edge check. I did not re-run it.
- **Step 2 (`verifyProjectGraph`): PASS.**
  - Edges are collected over every configuration of every subproject (`build.gradle.kts:91-93`).
  - A `GradleException` lists each forbidden edge with its ADR (`:94-96`).
  - `edgeAllowed` is the plan's rule word for word (`:72-80`).
  - The projectDir-outside-rootDir check is at `:95`.
- **Step 3: PASS.** Adding `:bff:gateway -> :bc:users` made the build fail with `:bff:gateway -> :bc:users (ARCHITECTURE-006)`, exit 1.
- **Step 4: PASS.**
  - `:bc:identity -> :bc:users` passed (exit 0).
  - Adding `:bc:authorization -> :bc:users` also passed (exit 0).
  - Adding `:bc:users -> :bc:identity` failed with only `:bc:users -> :bc:identity (IDENTITY-005)` listed, exit 1.
- **Step 5 (`verifyPackageLayout`): PASS** against the plan's wording, which is path-based (`:102-122`). See F1.
- **Step 6: PASS.** `bc/users/src/main/java/net/liqidator/app/core/identity/Stray.java` made the build fail, naming that file, exit 1.
- **Step 7: PASS.** The clean build exited 0 (section 6).
- **Step 8: PASS.** The new line is at `docs/implementation-gaps.md:9`.
- **Step 9: PASS.** Commit eb629fd.
- **Interfaces: PASS.** Both tasks are in group `verification`, and root `check` depends on both (`:99`, `:123`). In the build log both tasks ran as part of `build`.
- **Done-when: PASS.**

Extra probes I ran:

| Probe | Result |
|---|---|
| `:bc:users -> :bff:gateway` | FAIL, ARCHITECTURE-006 |
| `:apps:core-app -> :bff:gateway` | FAIL, ARCHITECTURE-007 |
| `:bc:users -> :apps:core-app` | FAIL, ARCHITECTURE-007 |
| `testImplementation` `:bc:users -> :bc:identity` | FAIL, IDENTITY-005 (test configurations are covered) |
| core-app file in `core/users/` | FAIL, ARCHITECTURE-004 |
| `projectDir = file("../probe-outside")` set in settings | FAIL, ARCHITECTURE-008 (the `..` path is normalised, so the check works) |
| Correct path but `package net.liqidator.app.core.identity;` inside `bc/users/.../core/users/` | **PASS, and `:bc:users:compileJava` also passes** (F1) |

## 2. ADR compliance

- **ARCHITECTURE-004: PARTIAL.**
  - Paths are enforced per project kind, and core-app is kept out of BC folders (`build.gradle.kts:102-107`).
  - The declared `package` is not checked (F1).
  - "One BC per direct child of core" is still covered by the exact-set Modulith test (`ArchitectureTest.java:13-18`).
- **ARCHITECTURE-006: PASS.**
  - BC -> BC is allowed; BC -> BFF and BFF -> BC are forbidden (`:76-77`). Shown by Step 3 and probe X1.
  - "BFF -> BFF forbidden": the plan allows `:bff:*` and bff-app to depend on `:bff:*` libraries (`:77`). That matches ARCHITECTURE-002 (a single BFF), so these are libraries inside one BFF, not BFF-to-BFF calls. Not a violation; see F4.
- **ARCHITECTURE-007: PASS.** core-app may depend only on BCs, `:platform` and `:contracts:*`; nothing may depend on `:apps:*` (`:75`, `:78`). Probes X2 and X3 confirm it.
- **ARCHITECTURE-008: PASS** for Gradle projects (`:95`, probe X7). Frontends brought in through `includeBuild` are not projects and are not checked; nothing like that exists today.
- **ARCHITECTURE-011: PARTIAL, as planned.** The Gradle project graph and the forbidden BFF edges are enforced in `check`. "On pull requests" is Task 8.
- **IDENTITY-005: PASS.** `forbiddenBcEdges` is at `:72`; Step 4c and probe X4 confirm it, including test configurations.
- **TECHNOLOGY-002: PASS.** Edges to `:platform` are allowed (`:74`). No versions were added. Build logic stays at the root, as decision D4 says.
- **TECHNOLOGY-008: PASS.** Edges to `:contracts:*` are allowed (`:74`). No contracts project exists yet.

## 3. Spring Modulith

- Nothing Modulith-related changed in this task.
- Modules are detected by package under `CoreApplication`: `ApplicationModules.of(CoreApplication.class)`.
- `ArchitectureTest` ran 2 tests, 0 failures, 0 errors: `verify()` passes and exactly users, identity, authorization and notifications are detected.
- The Gradle project check and the Modulith package check complement each other.
- F1 is the one gap between them: a class in users' jar that declares the identity package would be treated by Modulith as part of identity, with the same package split across two jars.

## 4. DDD boundaries

- No domain code changed.
- The Users -> Identity direction from IDENTITY-005 is now enforced at the Gradle level, which keeps Users independent of Identity.
- No shared models or repositories were added.

## 5. Code quality

- The rules are short and close the default to "not allowed": `else -> false` in both rules.
- The executor's four rulings are sound:
  - **Root left out of edge collection.** This is what the plan says. The only cost: a dependency declared on the root project's own configurations is not checked. Dependencies the root build file adds to subprojects are still checked, because they land on subproject configurations.
  - **`edgeAdr()`.** The plan requires naming the ADR an edge breaks.
  - **Package check fails when a project has no rule.**
  - **`notCompatibleWithConfigurationCache`.** The configuration cache is not enabled in `gradle.properties`.
- `edgeAdr` names the wrong ADR for project kinds with no rule (F2).
- Only `.java` files under `src/*/java` are scanned (F3).

## 6. Tests

| Command | Exit | Result |
|---|---|---|
| `./backend/gradlew -p backend clean build --no-build-cache` (WSL) | 0 | `BUILD SUCCESSFUL`, 52 actionable tasks, 52 executed; `:verifyPackageLayout` and `:verifyProjectGraph` ran; ArchitectureTest 2 tests, 0 failures, 0 errors, 0 skipped |
| `verifyProjectGraph`, 9 probe runs | as in section 1 | all as expected |
| `verifyPackageLayout`, 3 probe runs, plus `:bc:users:compileJava` for the wrong-package probe | as in section 1 | all as expected except F1 |

Afterwards `git status --short` shows `?? .claude/` only. The build log is outside the repo at `/tmp/t4-review-build.log` in WSL, and my probe script is at `C:\Users\pavol\AppData\Local\Temp\claude\s\907464246443\scratchpad\probe.sh`.

## 7. Findings

| ID | Severity | Blocking | Location | ADR / criterion | Evidence | Fix |
|---|---|---|---|---|---|---|
| F1 | MEDIUM | no | `backend/build.gradle.kts:113-118` | ARCHITECTURE-004 | The check compares file paths only. A file at `bc/users/.../core/users/Stray2.java` declaring `package net.liqidator.app.core.identity;` passes `verifyPackageLayout` and `compileJava`, because javac does not tie package to folder. | Also read each file's `package` line (one regex) and check it against the same prefix rule. Or record this in `implementation-gaps.md`. |
| F2 | LOW | no | `backend/build.gradle.kts:81-85` | Step 2 "the ADR it breaks" | Edges from project kinds with no rule (e.g. `:platform -> :bc:x`, or a future kind) are reported as ARCHITECTURE-006 although they fail on "no rule yet". | Return something like "no rule for project kind" in that case. |
| F3 | LOW | no | `backend/build.gradle.kts:115` | ARCHITECTURE-004 | Only `.java` under `src/*/java` is scanned. Custom `srcDir`s and generated sources (future proto stubs) are not. | Acceptable for now. Revisit when Task 7 or Phase 4 adds generated sources, or scan `sourceSets[*].allJava`. |
| F4 | LOW (info) | no | `backend/build.gradle.kts:77` | ARCHITECTURE-006 vs plan | The ADR's "BFF -> BFF forbidden" is read as applying to deployables. The plan allows `:bff:*` -> `:bff:*` library edges, which is consistent with the single BFF in ARCHITECTURE-002. | No change needed; a human may want this reading written down. |
| F5 | LOW | no | `backend/build.gradle.kts:90-93` | Executor ruling 1 | Dependencies declared on the root project's own configurations are not checked. | Optionally skip only the CycloneDX aggregate configuration instead of the whole root. Accepted as ruled. |

**Not checked:** Step 1 was confirmed by reading the baseline, not by re-running it. Frontends brought in through `includeBuild` are outside what `verifyProjectGraph` can see.
