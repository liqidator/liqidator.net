# Review ledger: docs/superpowers/plans/2026-12-13-phase-0-build-foundation.md, Task 6, run 01
Baseline: e32419763e964ff15a5a17cf6978f4d463680839 (task-start base, ledger)   Branch: phase-0   Started: 2026-12-13
Pre-existing changes (not part of the task): ?? .claude/ 
Guard: HEAD=7a12cc69b1141b98f37dbf06d253c64bff503335 refs=78fec4eb29b188814d44814e2462e875e72063c6
Test command: ./backend/gradlew -p backend clean build --no-build-cache (run inside WSL)
Round: 2/3 (remediation of F7, F8, F9)

| ID | Severity | Blocking | Status | Round found | Correction (files) | Evidence |
|----|----------|----------|--------|-------------|--------------------|----------|
| F1 | HIGH | yes | RESOLVED (review 2: mysql probe fails; no-op filter makes it pass; own build green verify-2) | 1 | DeclaredPomLicensesOnly filter + unionParentPomLicenses=false (backend/build.gradle.kts), inventory regenerated (uncommitted) | mysql-connector-j (GPL-2.0+FOSS exc.) passes checkLicense via Apache text detected in its bundled LICENSE file; confirmed by orchestrator: cyclonedx-gradle-plugin 3.6.1 POM declares no license yet passes as Apache-2.0. Fix needs a human policy decision (which license sources count) and a human approval (cyclonedx plugin) |
| F2 | MEDIUM | no | DEFERRED | 1 | - | inventory CSV records one license per module |
| F3 | LOW | no | DEFERRED | 1 | - | approval entries are regexes with unescaped dots |
| F4 | LOW | no | DEFERRED | 1 | - | EPL-2.0 URL rule renames regardless of name |
| F5 | LOW | no | DEFERRED | 1 | - | plan names pluginLicenseAudit; executor ruled buildScriptProjects |
| F6 | n/a | yes | ESCALATED -> human decided 2026-12-13 ("approve"): cyclonedx plugin 3.6.1 + activation-api 2.1.4 approved by version, normalizer rule "EPL 2.0"->EPL-2.0; recorded by orchestrator in allowed-licenses.json, normalizer bundle, approvals.md | fix 1 | - | after F1 fix 3 modules fail checkLicense (POM-declared only): org.cyclonedx:cyclonedx-gradle-plugin:3.6.1 [none], jakarta.annotation:jakarta.annotation-api:3.0.0 [EPL 2.0, GPL2 w/ CPE], jakarta.activation:jakarta.activation-api:2.1.4 [EDL 1.0]; human decision required (agents never add approvals) |
| F7 | HIGH | yes | FIXED_CLAIMED | 2 | nearest-declaring-POM filter reading Gradle cache POMs (backend/build.gradle.kts) | unionParentPomLicenses=false gives union of ALL ancestor POMs (jk1 PomReader:217-239), not nearest; jakarta.xml.bind-api 4.0.5 (parent: EDL 1.0 only) passes via EE4J grandparent EPL-2.0. Human must choose: accept union, or nearest-ancestor + approve xml.bind-api |
| F8 | MEDIUM | no->authorized | FIXED_CLAIMED | 2 | inputs.property licensePolicyVersion=3 (backend/build.gradle.kts) | filter body not part of generateLicenseReport inputs: stale UP-TO-DATE/FROM-CACHE after a body change |
| F9 | LOW | no->authorized | FIXED_CLAIMED | 2 | docs/README.md License gate line | README License gate section does not state the POM-only policy |
| F10 | n/a | yes | ESCALATED -> human approved 2026-12-13 ("I approve"): jakarta.xml.bind-api 4.0.5 by version, recorded by orchestrator | fix 2 | - | after F7 fix jakarta.xml.bind:jakarta.xml.bind-api:4.0.5 fails (nearest declaring POM = parent, EDL 1.0); human decision required |

Review 1 (review-1.md): CHANGES_REQUIRED. ADRs: ARCH-010 PARTIAL, TECH-015 PARTIAL (F1), TECH-010 PASS, TECH-002 PASS. Reviewer's clean build exit 0, ArchitectureTest 2/2.
Guard after review 1: unchanged (HEAD 7a12cc6, refs 78fec4eb, status only ?? .claude/).
Fix round 1 (fix-1.md): fixer PARTIALLY_FIXED: F1 FIXED (mysql probe RED->GREEN, mariadb 7a/7b still fail). Fixer did not verify unionParentPomLicenses semantics from source.
Guard after fix: HEAD/branch/refs unchanged; diff = backend/build.gradle.kts, docs/licenses/inventory.csv (task files only).
verify-1.log: own clean build exit 1, failing only in checkLicense on the 3 modules of F6 (tests did not run).
Human decision applied (uncommitted): allowed-licenses.json +2 entries, normalizer +1 rule, approvals.md +2 rows and rule note, inventory refreshed.
verify-2.log: own strict empty-cache clean build exit 0; checkLicense, verifyLicenseInventory, verifyPluginLicenseCoverage ran; ArchitectureTest 2/2.
Review 2 (review-2.md): CHANGES_REQUIRED. F1 RESOLVED; new blocking F7. Reviewer's clean build exit 0, ArchitectureTest 2/2. ADRs: ARCH-010 PARTIAL, TECH-015 PARTIAL (F7), TECH-010 PASS, TECH-002 PASS.
Guard after review 2: unchanged (HEAD 7a12cc6, refs 78fec4eb; 5 task files modified, ?? .claude/).
Stop condition: blocking count did not drop (round 1: F1; round 2: F7) and F7 needs a human decision.
Round-1 fixer was resumed by the user from its transcript view several times; guard showed no repo change; orchestrator stopped it before round 2 (one agent at a time).
Fix round 2 (fix-2.md): F7/F8/F9 FIXED claimed; PARTIALLY_FIXED overall. Note: filter reads POMs from the Gradle cache layout; a POM missing there keeps jk1's merged result (documented shortcut, possible fail-open) - for re-review.
Guard after fix 2: HEAD/branch/refs unchanged; no Gradle processes left; diff = 6 task files incl. docs/README.md.
verify-3.log: own strict EMPTY-cache clean build exit 1, failing only in checkLicense on jakarta.xml.bind-api 4.0.5 [Eclipse Distribution License - v 1.0] (filter works on a fresh cache).
verify-4.log: own strict empty-cache clean build exit 0 after recording the approval; all license checks and ArchitectureTest ran.
SCOPE CHANGE: the human edited docs/adr/technology/015-license-allowlist.md (uncommitted): license findings must not block local compilation/testing; PRs report only; release blocks. The Task 6 implementation (checkLicense, verifyLicenseInventory, verifyPluginLicenseCoverage in check/build) and the plan (Task 6 Done-when, Task 8 CI gate) now conflict with it, and it conflicts with ARCHITECTURE-010 ("block unknown/non-OSS licenses pending human review" in CI). Architectural decision required.
Remaining blockers: ADR conflict (escalated)
Final verdict: BLOCKED, TECHNOLOGY-015 changed by the human mid-loop; implementation and plan no longer match it, and it conflicts with ARCHITECTURE-010. Needs human decision before re-review 3.

2026-12-13: human approved jakarta.xml.bind-api 4.0.5 ("I approve"), recorded; verify-4 exit 0. Human rewrote TECHNOLOGY-015 and ARCHITECTURE-010 (status "Proposed Revision"): license verification must not block local builds; CI reports; release blocks. Task 6 (license tasks in `check`) no longer matches. Orchestrator drafted plan changes (scratchpad plan-change-task6-8.md) for human approval; no fixer dispatched.

Round 3/3 remediation: F11 (MEDIUM->blocking by human ADR revision: license checks in `check` contradict revised ARCHITECTURE-010 §1 / TECHNOLOGY-015) AUTHORIZED by human ("yes, it is accepted", plan changes approved and applied) -> FIXED_CLAIMED (fix-3.md).
Guard after fix 3: HEAD/branch/refs unchanged; 10 files modified (incl. human ADR edits and approved plan edits), ?? .claude/; no GradleDaemon running.
verify-5.log: own strict EMPTY-cache `clean build licenseGate` exit 0; core-app:test, checkLicense, verifyLicenseInventory, verifyPluginLicenseCoverage, licenseGate ran; plain `build --dry-run` lists 0 license tasks.
Next: re-review 3 (final).

Review 3 (review-3.md): APPROVED_WITH_NON_BLOCKING_FINDINGS. F1 RESOLVED (no regression); F7, F8, F9, F11 RESOLVED (own verify-5 green). F2-F5 DEFERRED. New, non-blocking, DEFERRED: F12 (ADR-010 status line / index title), F13 (filter fail-open if POM outside gradleUserHome cache, e.g. GRADLE_RO_DEP_CACHE; exposure 0/379), F14 (revised ADRs ask for automated tests of enforcement; only manual probes), F15 (plan line 7 and Task 8 Done-when contradict approved edits). All acceptance criteria PASS; ADRs ARCH-010, TECH-015, TECH-010, TECH-002 PASS.
Guard after review 3: unchanged (diff hash 8bdb6f47 as reviewer reported).
After review: human ("change it to accepted") -> orchestrator set ARCHITECTURE-010 status line to Accepted (F12 part 1; index title still old).
Final verdict: READY_FOR_APPROVAL, 3 remediation rounds; own strict empty-cache `clean build licenseGate` exit 0 (verify-5) after the last code change.
