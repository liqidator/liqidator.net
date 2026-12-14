## Task 6 (License gate): final review, round 3

**Verdict: APPROVED_WITH_NON_BLOCKING_FINDINGS**

- The required command passes with exit 0.
- Every probe the plan asks for behaves as specified.
- F1 has not regressed. F7, F8, F9 and F11 are resolved.
- No blocking finding remains.

**Scope.** I reviewed `git diff e324197`: commit 7a12cc6 on `phase-0` plus the uncommitted remediation. HEAD is still 7a12cc6. The untracked `.claude/` directory and the human ADR and plan edits are treated as authoritative, not reviewed as agent work.

### 1. Acceptance criteria (plan as it now stands)

| Item | Result | Evidence |
|---|---|---|
| Interfaces | PASS | `checkLicense`, `updateLicenseInventory`, `verifyLicenseInventory` and `licenseGate` exist (`backend/build.gradle.kts:224-227`, group verification). Root `check` depends only on `verifyLocksMatchCatalog`, `verifyProjectGraph` and `verifyPackageLayout` (lines 79, 109, 141). Every probe's `build` ran 0 license tasks. `pluginLicenseAudit` was replaced by `buildScriptProjects` (F5, deferred). |
| Step 1: plugin pinned, all configurations | PASS | Catalog has `license-report = "3.1.6"`. Lines 180-183 set `projects = allprojects` and `configurations = ALL`. The compileOnly probe fails, so compileOnly is covered. |
| Step 2: allowlist and normalizer | PASS | Exactly the 8 SPDX ids plus 8 name+version entries. Normalizer details are under section 7 "Human recording". |
| Steps 3/4: plugins covered | PASS | The report contains spring-boot-gradle-plugin, cyclonedx-gradle-plugin, the jk1 marker and transitive dependencies. `verifyPluginLicenseCoverage` checks the report against `buildscript-gradle.lockfile`. |
| Step 5: approvals only by the human | PASS | Every non-allowed module in the graph has a human approval entry. The approval list is exact (section 7). |
| Step 6: spring-core and junit-jupiter-api | PASS | Both are allowed in the real run, where the not-allowed JSON is empty. |
| Step 7a: mariadb as testImplementation | PASS | `build` exit 0 with 0 license tasks. `licenseGate` exit 1: `checkLicense` fails with `org.mariadb.jdbc:mariadb-java-client:3.5.11 - [LGPL-2.1-or-later]`. |
| Step 7b: mariadb as compileOnly | PASS | Same as 7a: `build` 0, gate 1 naming mariadb. |
| Step 8: green run | PASS | `clean build licenseGate` exit 0; `verifyLicenseInventory` ran. |
| Step 8: drift probe (caffeine 3.2.0, not yet in the graph) | PASS | `build` exit 0 with 0 license tasks. `licenseGate` exit 1 at `verifyLicenseInventory` only; `checkLicense` passed. |
| Step 9: docs | PASS | `docs/README.md:18` covers on-demand use, "not part of build" and the POM-only policy. `docs/implementation-gaps.md:3` has the required content, and the "do not merge dependency changes" line is gone. |
| Done when | PASS | Steps 4, 6 and 7 met. Approval rows exist for every non-allowed dependency. `build` and `licenseGate` are both green. |

### 2. ADR compliance

- **ARCHITECTURE-010: PASS for Task 6's scope.**
  - §1 is met: local build is independent of the gate (`build.gradle.kts:79,109,141,224-227`; all probes' `build` exit 0), reports run on demand, and findings are listed in `dependencies-without-allowed-license.json` and `inventory.csv`.
  - §3/§5: agents granted no exceptions.
  - CI (§2) is planned for Task 8 and release enforcement for Phase 7; both are recorded as gaps.
  - Two documentation items remain: the status line still reads "Proposed Revision" (F12), and the "automated tests verify enforcement behavior" requirement is not met yet (F14).
- **TECHNOLOGY-015: PASS.**
  - It uses jk1, has a repository exception registry (`allowed-licenses.json` plus `docs/licenses/approvals.md`) with human-only approvals, and compilation and tests are independent of the gate.
  - Verification is not silently disabled: `licenseGate` exists and is documented.
  - "Tests verify the policy": manual probes only (F14).
- **TECHNOLOGY-010: PASS.** The license check is a separate tool, the jk1 version is pinned, and `cyclonedxBom` is still wired to `build`.
- **TECHNOLOGY-002: PASS.** The plugin version comes from the catalog. The probes used inline versions, which were not kept.

### 3. Spring Modulith

- Not changed by this task.
- `ArchitectureTest` (`verify()` and `detectsAllBoundedContexts`): 2 tests, 0 failures, 0 errors, 0 skipped.
- No module, package or project edge changed.

### 4. DDD

Not applicable. This is a build-only change and no domain code was touched.

### 5. Code quality

**How the F7 filter behaves** (`build.gradle.kts:146-177`):
- For every module it clears manifests and bundled license files unconditionally (line 170), before the cache lookup. So even the fallback path can never pass a module on manifest or LICENSE-file text, and F1 cannot come back that way.
- It reads the module's own POM. If that declares no licenses, it walks `<parent>` to the nearest POM that declares any. An unresolvable parent gives an empty list, so the module fails.
- I added a `println` in a throwaway copy to see what the filter does for each module:
  - Warm Gradle home: 379 module entries, 0 cases where the POM was missing from the cache.
  - Empty `--gradle-user-home`: also 379 and 0; `checkLicense` green.
  - jakarta.xml.bind-api 4.0.5 resolves to [Eclipse Distribution License - v 1.0] only.
  - jakarta.activation-api 4.0.5 → [EDL 1.0]; annotation-api → [EPL 2.0, GPL2 w/ CPE]; cyclonedx-gradle-plugin → []; jackson-databind 2.22.3 and 3.1.8 → [The Apache Software License, Version 2.0]. This matches the fixer's "unchanged" claim.

**Can the shortcut at line 152 fail open?** Only if a POM is outside `<gradleUserHome>/caches/modules-2/files-2.1`. The realistic case is a Gradle read-only dependency cache (`GRADLE_RO_DEP_CACHE`), which CI sometimes uses.
- Even then the fallback is jk1's union of all ancestor POMs, not manifests or bundled files.
- It happens silently: line 171 neither logs nor fails.
- I could not reproduce it. Gradle downloaded into the new home instead of reading from the read-only cache. `--offline` with a read-only cache failed at plugin resolution, so it fails closed.
- Today the exposure is 0 modules → F13, LOW.

**F8**: `inputs.property("licensePolicyVersion", "3")` and the comment telling people to bump it are present (line 192). This relies on people remembering to bump it, which is acceptable as documented.

### 6. Test verification (all run inside WSL)

- **Required command** `./backend/gradlew -p backend clean build licenseGate --no-build-cache`, in the real repo:
  - EXIT 0, BUILD SUCCESSFUL, 57 tasks executed.
  - `checkLicense`, `verifyLicenseInventory`, `verifyPluginLicenseCoverage` and `licenseGate` all ran.
  - The not-allowed JSON is empty.
  - Tests: core-app `ArchitectureTest` 2/2 passed; the other projects have no test sources.
- **Probes**, each in a fresh throwaway copy (`~/rv6r3-*`, deleted afterwards). Each ran `resolveAndLockAll --write-locks --dependency-verification lenient`, then `clean build`, then `licenseGate --continue`:

| Probe | Lock | Build | Gate | What failed |
|---|---|---|---|---|
| mariadb testImplementation | 0 | 0 | 1 | `checkLicense` on mariadb 3.5.11 [LGPL-2.1-or-later], plus inventory drift |
| mariadb compileOnly | 0 | 0 | 1 | same |
| mysql-connector-j 9.1.0 (BOM resolves 26.10.0) | 0 | 0 | 1 | `checkLicense`: "The GNU General Public License, v2 with Universal FOSS Exception, v1.0" |
| xml.bind approval removed, no lock step | – | 0 | 1 | `checkLicense` only: `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5 - [Eclipse Distribution License - v 1.0]` |
| drift, caffeine 3.2.0 | 0 | 0 | 1 | `verifyLicenseInventory` only |
| empty Gradle home, filter instrumented | – | – | – | `checkLicense` green, 0 POMs missing from the cache |

- **Clean-up:** I stopped every daemon I started and deleted the temporary homes, copies and logs.
- **Final state:**
  - `git status` shows exactly the 10 ` M` files plus `?? .claude/`.
  - The `git diff` sha256 is the same before and after (8bdb6f47…).
  - HEAD is 7a12cc6 on `phase-0`, and no Gradle process is left.
  - The shared `~/.gradle` cache gained entries for the probe artifacts, which is harmless.

### 7. Findings

| ID | Severity | Blocking | Status | Location | ADR / criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|---|
| F1 | HIGH | no | RESOLVED, no regression | `build.gradle.kts:170` | ARCH-010, TECH-015 | mysql probe: gate exit 1 on its POM license; manifests and license files cleared unconditionally | none |
| F2 | MEDIUM | no | UNRESOLVED (deferred) | `docs/licenses/inventory.csv:39` | ARCH-010 evidence | annotation-api is shown only as "GPL2 w/ CPE"; its EPL 2.0 alternative is not visible | as deferred |
| F3 | LOW | no | UNRESOLVED (deferred) | `allowed-licenses.json:56` etc. | TECH-015 | `moduleName` regexes with unescaped dots | as deferred |
| F4 | LOW | no | UNRESOLVED (deferred) | `license-normalizer-bundle.json:103` | TECH-015 | the epl-v20 URL rule still renames regardless of the license name | as deferred |
| F5 | LOW | no | UNRESOLVED (deferred, accepted ruling) | `build.gradle.kts:182`; plan Task 6 Interfaces and Step 3 | plan Step 3 | `buildScriptProjects` is used; the plan still names `pluginLicenseAudit` | as deferred |
| F7 | HIGH | no | RESOLVED | `build.gradle.kts:146-177` | TECH-015; human nearest-ancestor policy | xml.bind-api resolves to EDL 1.0 only and fails without its approval; 0 modules changed apart from it; works on a fresh Gradle home | none |
| F8 | MEDIUM | no | RESOLVED | `build.gradle.kts:191-192` | ARCH-010 gate integrity | policy-version input plus a bump comment | none |
| F9 | LOW | no | RESOLVED | `docs/README.md:18` | docs | the policy sentence is present and matches the code | none |
| F11 | HIGH | no | RESOLVED | `build.gradle.kts:79,109,141,224-227` | ARCH-010 §1, TECH-015 | no license task in `check`; probe builds green with 0 license tasks | none |
| F12 | LOW | no | NEW (documentation only, not a task defect) | `docs/adr/architecture/010-oss-licenses-sbom.md:3` and `docs/adr/architecture/README.md:12` | ADR record | status line says "Proposed Revision"; the README index still says "Accepted" with the old title; the human accepted the revision verbally | Human: set Status to Accepted and update the index title |
| F13 | LOW | no | NEW | `build.gradle.kts:152,171` | TECH-015 "must not be silently disabled" | if a POM lives outside `gradleUserHome/caches/modules-2/files-2.1` (e.g. `GRADLE_RO_DEP_CACHE`), the filter silently keeps jk1's union of all ancestors (manifests still cleared). Exposure today is 0 of 379 entries, warm and fresh home. | When Task 8 adds CI: fail, or at least warn, when a module has `m.poms` non-empty but no cached POM, or don't use a read-only cache in CI |
| F14 | MEDIUM | no | NEW (plan/ADR gap) | ARCH-010 Verification "Automated tests verify enforcement behavior"; TECH-015 Verification "Tests verify the license enforcement policy" | revised ADRs vs. plan | the gate's negative behaviour (mariadb, mysql, drift) is checked only by manual probes; the plan does not ask for an automated test | Human: decide whether Task 8 (CI negative run) or Phase 7 covers this, and record it in the Traceability table |
| F15 | LOW | no | NEW (plan text, not Task 6 work) | plan line 7 ("root `check` lifecycle runs every verification") and line 340 (Task 8 "Step 4 fails as expected") | plan consistency | both contradict the approved edits: the license gate is no longer in `check`, and Task 8 Step 4 now expects a green job | Human or orchestrator: align the Architecture line and Task 8's Done-when |

**Human recording: exact, nothing broader.**
- `allowed-licenses.json` has exactly the 8 SPDX ids plus 8 `moduleName`+`moduleVersion` entries: aopalliance 1.0, antlr4-runtime 4.7.2, the Spring Boot marker 4.2.0, the cyclonedx marker 3.6.1, the jk1 marker 3.1.6, cyclonedx-gradle-plugin 3.6.1, jakarta.activation-api 2.1.4 and jakarta.xml.bind-api 4.0.5. No license-wide entries were added.
- The normalizer diff adds only `"EPL 2\\.0"` → EPL-2.0.
- `approvals.md` has 8 matching rows with approver and date, plus the note for the normalizer rule.
- I did not confirm from jk1 source whether `licenseNamePattern` is matched in full or as a substring.

### 8. Verdict
APPROVED_WITH_NON_BLOCKING_FINDINGS

I did not reproduce the read-only-cache fail-open (F13), so it rests on reading the code. I also did not re-run the README re-lock command with an empty home.
