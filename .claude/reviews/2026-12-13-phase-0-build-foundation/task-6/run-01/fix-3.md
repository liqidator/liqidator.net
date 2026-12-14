# Fix 3 (round 3), implementation-fixer report (condensed verbatim points)
F11: FIXED. Removed both `tasks.named("check") { dependsOn(...) }` license lines from backend/build.gradle.kts; added `licenseGate` (group verification, description) depending on checkLicense, verifyPluginLicenseCoverage, verifyLicenseInventory. Policy, filter, licensePolicyVersion, allowlist, normalizer, approvals unchanged.
docs/README.md: License gate section says run `./gradlew licenseGate` when changing dependencies and before a release, not part of build; re-lock command ends `... updateLicenseInventory build licenseGate`.
docs/implementation-gaps.md: removed "do not merge dependency changes"; gate on demand, plugins covered, CI reporting in Task 8, release enforcement not implemented (Phase 7).
Evidence (throwaway copy /tmp/probe, deleted): mariadb 3.5.1 (locked 3.5.11) in bc/users. RED with old wiring: build FAILED at checkLicense naming mariadb-java-client:3.5.11 [LGPL-2.1-or-later]. GREEN: build SUCCESSFUL; licenseGate FAILED at checkLicense naming mariadb. Drift probe (caffeine 3.2.0): build SUCCESSFUL; licenseGate FAILED at verifyLicenseInventory.
Real repo: `build --dry-run | grep -ci checkLicense` = 0; `clean build licenseGate --no-build-cache` BUILD SUCCESSFUL.
Not checked: empty-Gradle-home re-lock command from README line 13. One GradleDaemon possibly left (pre-existing?). Nothing committed.
Status: F11 FIXED; F2-F5 DEFERRED; F7-F9 OUT_OF_SCOPE (awaiting re-review).
