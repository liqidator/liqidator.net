## Remediation report, Task 4, run-01, F1

**Status: READY_FOR_REVIEW. F1 is FIXED.**

### Summary
`verifyPackageLayout` now also reads each Java file's declared `package` line. It fails a file whose declared package differs from its folder path, and a file with no package declaration. The change is confined to `verifyPackageLayout`. The `packageAllowed` function and the other checks are untouched.

### Findings Resolution Matrix
| ID | Severity | Status |
|---|---|---|
| F1 | MEDIUM (ARCHITECTURE-004) | FIXED |

- **Root cause:** the check compared file paths only and never looked at file contents.
- **File modified:** `/home/liqidator/projects/liqidator.net/backend/build.gradle.kts` (UNC path `\\wsl.localhost\Ubuntu-24.04\home\liqidator\projects\liqidator.net\backend\build.gradle.kts`). Only the `verifyPackageLayout` body changed.
- **Correction:**
  - For each file, the folder (the path after `src/<set>/java/`) is checked with the existing `packageAllowed` rule.
  - The first `package x.y;` line is read by regex.
  - The declared package must equal the folder, converted from slashes to dots.
  - Each offender is reported as `project: src/path (reason)`.
- **Known limit, marked in a code comment:** the regex takes the first `package` line and does not parse comments or strings. Upgrade it if a source ever embeds a `package` line before the real one.

### Verification evidence
Probe files were created, run through `./gradlew verifyPackageLayout -q`, and deleted. Each one failed as intended.
- **RED before the fix:** `bc/users/.../core/users/Stray2.java` declaring `...core.identity` gave `exit=0`, so the defect was reproduced.
- **After the fix, F1 probe:**
  - Exit 1.
  - Output: `:bc:users: src/main/java/net/liqidator/app/core/users/Stray2.java (declares package net.liqidator.app.core.identity, folder is net.liqidator.app.core.users)`.
- **Wrong package in another BC's folder:** `bc/identity/.../identity/Wrong.java` declaring `...core.users` failed (exit 1) with the reason named.
- **Folder and package mismatch within one BC:** `bc/users/.../users/sub/Deep.java` declaring `...core.users` failed (exit 1) with the reason named.
- **No package declaration:** `NoPkg.java` failed (exit 1) with "(no package declaration)".
- **Step 6 negative check:** `bc/users/.../identity/Stray.java` still failed (exit 1), naming the file.
- **Clean tree:** `verifyPackageLayout` passed (exit 0) after all probes were removed.
- **Full build:** `./backend/gradlew -p backend clean build --no-build-cache` ended `BUILD SUCCESSFUL in 3s`, with 52 actionable tasks, all executed.
- **`git status --short`:** ` M backend/build.gradle.kts` and `?? .claude/` only. All probe files are gone.

### Architecture compliance
- **ADR:** ARCHITECTURE-004 is now enforced for declared packages as well as paths.
- **Spring Modulith boundaries and dependencies:** no changes.
- **Build logic:** it stays in the root `build.gradle.kts` (D4).
- **New architectural risks:** none.
- **`docs/implementation-gaps.md`:** line 9 is still accurate, so I did not edit it.

### Remaining issues
F2 to F5 are out of scope and were not touched. Nothing was committed, stashed or pushed. I did not invoke the implementation-reviewer, which must verify independently.

Not checked: probe files with `package` in comments, or in non-main source sets, because the regex shortcut is a known limit.
