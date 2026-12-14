# Review ledger: docs/superpowers/plans/2026-12-13-phase-0-build-foundation.md, Task 4, run 01
Baseline: ef0429752d25b85f39ab2ad01e9c1022fb14c7e4 (task-start base, ledger)   Branch: phase-0   Started: 2026-12-13
Pre-existing changes (not part of the task): ?? .claude/ (agents, skill, this ledger)
Guard: HEAD=eb629fdda1fda0b0ea5817e487f97d9fe84116bd refs=555b2976f40b1b14958ac89a4b9aed34f7bdd0b0
Test command: ./backend/gradlew -p backend clean build --no-build-cache (run inside WSL)
Round: 1 remediation round; 2 reviews

| ID | Severity | Blocking | Status | Round found | Correction (files) | Evidence |
|----|----------|----------|--------|-------------|--------------------|----------|
| F1 | MEDIUM | yes (human, 2026-12-13 "fix") | RESOLVED | 1 | verifyPackageLayout checks declared package (backend/build.gradle.kts, uncommitted) | review-1 probe: wrong `package` line in correct folder passes verifyPackageLayout and compileJava; ARCHITECTURE-004 PARTIAL |
| F2 | LOW | no | DEFERRED | 1 | - | edgeAdr reports ARCHITECTURE-006 for project kinds with no rule |
| F3 | LOW | no | DEFERRED | 1 | - | only src/*/java scanned; generated sources later |
| F4 | LOW (info) | no | DEFERRED | 1 | - | BFF->BFF read as deployables; consistent with ARCHITECTURE-002 |
| F5 | LOW | no | DEFERRED | 1 | - | root project's own configurations unchecked (executor ruling 1) |
| F6 | LOW | no | DEFERRED | 2 | - | block-comment decoy before real package passes (documented regex shortcut) |
| F7 | LOW | no | DEFERRED | 2 | - | fails closed on legal Java: same-line annotated package-info, spaced dots, module-info |

Review 1 verdict: APPROVED_WITH_NON_BLOCKING_FINDINGS. ADRs: ARCH-004 PARTIAL (F1), ARCH-011 PARTIAL as planned (PR enforcement = Task 8), others PASS.
Guard after review 1: unchanged (HEAD eb629fd, refs 555b2976, status only ?? .claude/).
verify-1.log: clean build --no-build-cache exit 0, 52 tasks, verifyProjectGraph + verifyPackageLayout ran, ArchitectureTest 2/2 (verify() passes).
Fix round 1 (fix-1.md): fixer FIXED F1. Guard after fix: HEAD/branch/refs unchanged; diff vs ef04297 = backend/build.gradle.kts, docs/implementation-gaps.md (task files only); uncommitted: M backend/build.gradle.kts.
verify-2.log: clean build --no-build-cache exit 0, 52 tasks, both checks ran, ArchitectureTest 2/2.
Review 2 (review-2.md): APPROVED_WITH_NON_BLOCKING_FINDINGS. F1 RESOLVED (probes exit 1). ADRs: ARCH-004/006/007/008/IDENTITY-005/TECH-002/008 PASS; ARCH-011 PARTIAL, PR enforcement is Task 8 (out of task scope). Step 1 UNKNOWN in review 2 (historical; PASS by inspection in review 1, observed exit 0 by executor).
Guard after review 2: HEAD/branch/refs unchanged; working tree = M backend/build.gradle.kts, ?? .claude/ (as after fix).
Final test evidence: verify-2.log (after the last change; reviewer changed nothing): exit 0, ArchitectureTest 2/2.
Remaining blockers: none
Final verdict: READY_FOR_APPROVAL, with notes: ARCH-011 PARTIAL is Task 8 scope; Step 1 is historical. F1 fix uncommitted, awaiting human.
