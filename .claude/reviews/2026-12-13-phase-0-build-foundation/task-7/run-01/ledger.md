# Review ledger: docs/superpowers/plans/2026-12-13-phase-0-build-foundation.md, Task 7, run 01
Baseline: 6267b22 (argument; = task-start base)   Branch: phase-0   Started: 2026-12-13
Pre-existing changes (not part of the task): ?? .claude/
Guard: HEAD=69ed8d55e7e5318dd8401c67954e794c6a090054 refs=7a885dc94e2f1d89a01a06f054d6a00cdaec1201
Round: 0/3 (no remediation)
Test command: ./backend/gradlew -p backend clean build --no-build-cache

| ID | Severity | Blocking | Status | Round found | Correction (files) | Evidence |
|----|----------|----------|--------|-------------|--------------------|----------|
| F1 | MEDIUM | no | DEFERRED | 1 | - | branch=main needs local refs/heads/main; CI checkout has only origin/main -> fails closed; handle in Task 8 |
| F2 | LOW | no | DEFERRED | 1 | - | buf digest in build.gradle.kts, not the catalog (ruling defensible) |
| F3 | LOW | no | DEFERRED | 1 | - | approvals row calls whole image Apache-2.0; Alpine base bundles GPL-2.0 git/busybox (build-time only) |
| F4 | LOW | no | DEFERRED | 1 | - | PACKAGE_DIRECTORY_MATCH exception: human decides before Phase 4 codegen whether to move users.proto |

Review 1 (review-1.md): APPROVED_WITH_NON_BLOCKING_FINDINGS; all acceptance criteria PASS; reviewer build exit 0, ArchitectureTest 2/2. ADRs: TECH-008 PASS, ARCH-010 PASS, TECH-015 PASS, TECH-010 PASS, ARCH-011 PARTIAL (CI is Task 8), TECH-002 PARTIAL (digest outside catalog, ruling defensible).
Guard after review 1: unchanged. verify-1.log: own clean build exit 0.
Remaining blockers: none
Final verdict: BLOCKED (human decision only): no blocking findings and green build, but two ADRs PARTIAL (ARCH-011 by plan scope, TECH-002 by executor ruling); READY_FOR_APPROVAL requires PASS/NOT_APPLICABLE. Human decides whether to accept.
