## Task 4 review, round 2: structural rules (project graph and package layout)

The F1 fix works: every probe of the stray-file case failed as it should. The full build passes. I found no new blocking issue.

**Scope reviewed:** `git diff ef04297`, which is commit eb629fd on `phase-0` plus the uncommitted remediation in `backend/build.gradle.kts`. The remediation changes only `verifyPackageLayout` (lines 108-131); the rest of that diff is identical to eb629fd. The untracked `.claude/` directory was excluded.

### 1. Acceptance criteria
- **Step 1 (show the gap): UNKNOWN.** This happened before the check existed and can't be replayed now. It doesn't affect the "Done when" condition.
- **Step 2 (`verifyProjectGraph`): PASS.**
  - `edgeAllowed` matches the plan verbatim (build.gradle.kts:72-80).
  - Edges are collected from every configuration of every subproject (:91-93).
  - A `GradleException` lists each forbidden edge with its ADR (:94-96).
  - The "project outside rootDir" check (ARCHITECTURE-008) is present (:95). I did not probe it.
- **Step 3: PASS.** Adding `implementation(project(":bc:users"))` to bff/gateway made `verifyProjectGraph` exit 1 with `:bff:gateway -> :bc:users (ARCHITECTURE-006)`.
- **Step 4: PASS.** I added the edges one after another:
  - identity->users: exit 0.
  - plus authorization->users: exit 0.
  - plus users->identity: exit 1 with `:bc:users -> :bc:identity (IDENTITY-005)`.
- **Step 5 (`verifyPackageLayout`): PASS.** The folder rules are at :102-107, and the folder-vs-declared-package check is at :118-124.
- **Step 6: PASS.** `bc/users/.../core/identity/Stray.java` made the task exit 1 and named `:bc:users: src/main/java/net/liqidator/app/core/identity/Stray.java`.
- **Step 7: PASS.** The clean build succeeded (see section 6).
- **Step 8: PASS.** docs/implementation-gaps.md:9 was updated.
- **Step 9: PASS** for eb629fd. The remediation is still uncommitted and has to be committed before the task is closed.
- **Interfaces: PASS.** Both tasks are in group `verification`, and `check` depends on both (:99, :131). Both ran in the build log.
- **Done when: PASS.** Steps 3, 4 and 6 failed and passed exactly as the plan expects, and Step 7 is green.

### 2. ADR compliance
- **ARCHITECTURE-004: PASS.**
  - The folder roots are enforced at :102-107. The declared package must equal its folder (:119-123).
  - A new direct child of `core` placed in core-app is caught by `ArchitectureTest.detectsAllBoundedContexts`.
  - Remaining evasion: a deliberate decoy inside a block comment (F6, low).
- **ARCHITECTURE-006: PASS.**
  - BFF->BC, bff-app->BC and BC->BFF all failed in my probes.
  - BFF->BFF is still allowed by the plan's rule (F4, deferred).
- **ARCHITECTURE-007: PASS.** core-app->BC is allowed; BC->`:apps:*` fails with ARCHITECTURE-007 (probed).
- **ARCHITECTURE-008: PASS (code only).** The check is at :95; no probe was run.
- **ARCHITECTURE-011: PARTIAL, as expected.** The checks run in `check`; pull-request enforcement belongs to Task 8.
- **IDENTITY-005: PASS.** users->identity fails, including through `testImplementation(testFixtures(project(":bc:identity")))` (probed).
- **TECHNOLOGY-002: PASS.** Edges to `:platform` are allowed, and no local versions were added.
- **TECHNOLOGY-008: PASS.** Edges to `:contracts:*` are allowed. No such projects exist yet, and the gaps doc notes that they will need a rule.

### 3. Spring Modulith
- Module detection is unchanged by this task. `ArchitectureTest` passed 2/2: `verify()` plus the check that exactly users, identity, authorization and notifications are detected.
- The new Gradle checks complement Modulith; they don't replace it.

### 4. DDD boundaries
- No domain code changed.
- The users->identity ban from IDENTITY-005 is now enforced at build level.
- The fix closes the F1 gap, where a class in the users jar could declare itself part of the identity package.

### 5. Code quality
- The remediation is small and fails closed.
- A known shortcut is commented at :118 (regex, no comment parsing). It is acceptable.
- Minor points:
  - The `Regex` is built once per file instead of once in total. This is negligible at this size.
  - The gaps doc doesn't mention the check of declared packages.
- Executor rulings:
  - Edge collection over subprojects only: acceptable (F5).
  - `edgeAdr`: acceptable.
  - Fail closed when a project has no rule: correct (the `:platform` probe failed as intended).
  - `notCompatibleWithConfigurationCache`: acceptable.

### 6. Test verification
- `./backend/gradlew -p backend clean build --no-build-cache` (inside WSL): exit 0, BUILD SUCCESSFUL, 52 actionable tasks, 52 executed.
  - Both `:verifyPackageLayout` and `:verifyProjectGraph` ran.
  - core-app `ArchitectureTest`: 2 tests, 0 failures, 0 errors, 0 skipped.
- Package probes with `./gradlew -q verifyPackageLayout`; each file was created, checked and then deleted.
  - **Failed (exit 1), as intended:**
    - The F1 stray: users folder, `package ...core.identity`.
    - The Step 6 stray.
    - The identity BC's folder declaring `...core.authorization`.
    - The subpackage `users/internal` declaring `...core.users`.
    - A file with no package declaration.
    - A file in the default package at the source root.
    - A test source set file with the wrong package.
    - A bff/gateway file declaring `...core.users`.
    - core-app in folder `core/users`.
    - core-app `core/C.java` declaring `...core.users`.
    - Sources under `:platform`.
    - A Javadoc `* package` decoy, which is correctly ignored, so the real wrong package is reported.
  - **Passed (exit 0), as intended:**
    - A license header plus `// package` comment.
    - A package-info with its annotation on the line before `package`.
    - CRLF line endings.
    - A package declaration split across lines.
    - `package x; class O {}` on one line.
  - **Notable:**
    - A block-comment decoy slipped through (exit 0, F6).
    - These legal-Java cases fail, so the check fails closed (F7): an annotation on the same line as the package in package-info, `package net . liqidator...;` (spaced dots), and module-info.java.
    - A BOM fails too; javac generally rejects a BOM anyway.
    - `.java` files under `src/main/kotlin` are not scanned (F3).
- Graph probes with `./gradlew -q verifyProjectGraph`: results as listed in sections 1 and 2.
- **Working tree after the review:** `git status --short` shows only ` M backend/build.gradle.kts` and `?? .claude/`. The scratch files were in WSL `/tmp` and have been removed.

### 7. Findings

| ID | Severity | Blocking | Status | Location | ADR / criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|---|
| F1 | MEDIUM | yes | RESOLVED | backend/build.gradle.kts:118-123 | ARCHITECTURE-004 | The F1 stray, the wrong package in another BC's folder, a folder/package mismatch and a missing declaration all exit 1 with specific messages | Commit the uncommitted remediation |
| F2 | LOW | no | UNRESOLVED (deferred) | :81-85 | ARCHITECTURE-006 | Unchanged: `else -> "ARCHITECTURE-006"` | As deferred |
| F3 | LOW | no | UNRESOLVED (deferred) | :113 | ARCHITECTURE-004 | A `.java` file in `src/main/kotlin` passed | As deferred |
| F4 | LOW | no | UNRESOLVED (deferred) | :77 | ARCHITECTURE-006 / -002 | `:bff:` -> `:bff:` is still allowed | As deferred; a human should confirm that reading |
| F5 | LOW | no | UNRESOLVED (deferred) | :91 | ARCHITECTURE-006 | Only subprojects are checked; the root is not | As deferred |
| F6 | LOW | no | NEW | :118-119 | ARCHITECTURE-004 | A `/*\npackage net.liqidator.app.core.users;\n*/` decoy before `package net.liqidator.app.core.identity;` in the users folder passes (exit 0) and compiles. It needs deliberate intent; this is the documented shortcut | Optional: strip `/* */` and `//` comments before matching, or note the limit in implementation-gaps.md |
| F7 | LOW | no | NEW | :119 | ARCHITECTURE-004 | Legal Java is rejected as "no package declaration": `@Anno package x;` on one line in package-info.java, `package net . liqidator...;`, and module-info.java (rejected by the folder rule). The failures are closed, not open | Optional: allow annotations before `package` on the same line, if Modulith `package-info` files are written that way later |

### 8. Verdict
APPROVED_WITH_NON_BLOCKING_FINDINGS

The one blocking finding, F1, is fixed, but the fix is still uncommitted, so commit it before closing the task. I did not probe the "project outside rootDir" check (ARCHITECTURE-008), and I did not run `compileJava` against the decoy file; that it compiles is standard javac behaviour.
