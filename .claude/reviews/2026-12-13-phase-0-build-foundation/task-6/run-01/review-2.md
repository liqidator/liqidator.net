## Task 6 (License gate), review round 2

**Verdict: CHANGES_REQUIRED.** One finding blocks approval: F7, a human policy decision that the gate does not implement correctly.

**Summary:** The F1 fix works. mysql-connector-j now fails, and both mariadb probes and the inventory-drift probe fail as the plan expects. The human decisions are recorded exactly and go no further than approved. Two problems remain:
- **F7 (blocking):** with `unionParentPomLicenses = false`, jk1 3.1.6 does not give "the parent POM when the own POM declares none". It gives the union of all ancestor POMs. Because of that, jakarta.xml.bind-api 4.0.5 (its parent declares only EDL 1.0) passes without human approval, through its generic EE4J grandparent POM.
- **F8 (not blocking):** changes inside the filter's code are not part of the report task's inputs. Probes show stale up-to-date and build-cache results.

### Scope
- Baseline is e324197. The task commit is 7a12cc6 on `phase-0`; the remediation is uncommitted (5 files).
- I left `.claude/` out.
- Reviewed files: `backend/build.gradle.kts`, `backend/config/licenses/*.json`, `backend/gradle/libs.versions.toml`, `backend/gradle.properties`, `backend/buildscript-gradle.lockfile`, `backend/gradle/verification-metadata.xml`, `docs/README.md`, `docs/implementation-gaps.md`, `docs/licenses/approvals.md`, `docs/licenses/inventory.csv`.
- I checked jk1 behaviour against the plugin's own source code at tag v3.1.6 (downloaded to a temporary folder and deleted afterwards).

### 1. Acceptance criteria
| Step | Result | Evidence |
|---|---|---|
| 1 Plugin, all configurations | PASS | Version is in the catalog (`libs.versions.toml` license-report = 3.1.6). `build.gradle.kts:151-154` sets `projects = allprojects` and `configurations = ALL`; in jk1 an empty array means every resolvable configuration plus their extendsFrom (`ProjectReader:93-107`). |
| 2 Allowlist and normalizer | PASS (the allowlist adds only human-approved name+version entries) | `allowed-licenses.json` has exactly the 8 SPDX ids plus 7 name+version approvals. The normalizer matches full, case-insensitive names (`LicenseBundleNormalizer:393`). |
| 3 Plugin coverage | PASS, by another route (F5, deferred) | `buildScriptProjects = arrayOf(project)` (line 153). Buildscript configurations are merged into `data.configurations` (`ProjectReader:60-63`), so the filter covers them as well. |
| 4 Coverage check | PASS | `verifyPluginLicenseCoverage` ran green inside `build`. |
| 5 First run, stop for the human | PASS | The human approvals are recorded (see below). |
| 6 Dual licenses | PASS | From the check JSON: spring-core 7.1.0 → [Apache-2.0]; junit-jupiter-api 6.1.3 → [EPL-2.0]; logback → [EPL-2.0, LGPL-2.1-only]; jna → [Apache-2.0, LGPL-2.1-or-later]. |
| 7a mariadb as testImplementation | PASS | FAIL as expected: `org.mariadb.jdbc:mariadb-java-client:3.5.11 - [LGPL-2.1-or-later]`. The BOM raised 3.5.1 to 3.5.11. |
| 7b mariadb as compileOnly | PASS | FAIL with the same message. |
| 8 Inventory drift | PASS | Added caffeine 3.2.0 (resolved to 3.3.1), which was not yet in the graph. `checkLicense` passed and `verifyLicenseInventory` FAILED with "does not match the license report". |
| 9 Docs | PASS | `implementation-gaps.md:2-3` still has "do not merge dependency changes". The README does not describe the declared-POM-only policy (F9). |
| Done when: every non-allowed dependency has a human approval row | **FAIL** | jakarta.xml.bind-api 4.0.5 has neither an allowed license under the human policy nor an approval row (F7). |
| Done when: `./gradlew build` green | PASS | Exit 0. |

**Probe the caller asked for:** `testImplementation("com.mysql:mysql-connector-j:9.1.0")` in bc/users (resolved to 26.10.0) gives `checkLicense FAILED: com.mysql:mysql-connector-j:26.10.0 - [The GNU General Public License, v2 with Universal FOSS Exception, v1.0]`. With the filter body turned into a no-op and a forced re-run, the same dependency passes with [Apache-2.0, GPL…]. So the filter alone is what closes F1.

**Human decisions are recorded exactly, nothing broader:**
- `allowed-licenses.json:47-54`: the two new entries are name+version only (cyclonedx-gradle-plugin 3.6.1, jakarta.activation-api 2.1.4).
- `license-normalizer-bundle.json:113-116`: one new rule, `"EPL 2\\.0"` → EPL-2.0, full match only.
- `approvals.md:23-26`: matching rows plus a note on the normalizer rule.
- The refreshed inventory matches the report: `verifyLicenseInventory` is green.

### 2. ADR compliance
- **ARCHITECTURE-010: PARTIAL.**
  - Done well: plugins and all configurations are covered (`build.gradle.kts:151-158`) and evidence is recorded in `docs/licenses/inventory.csv`.
  - Gap: one module whose nearest declared license is EDL-1.0 gets automatically approved through an umbrella grandparent POM (F7). The ADR says not to auto-approve ambiguous terms (`010-oss-licenses-sbom.md:13`).
  - CI enforcement is out of scope (Task 8).
- **TECHNOLOGY-015: PARTIAL.**
  - Done well: the allowlist is exact, and approvals are per dependency+version with recorded reasons.
  - Gap: "any other … license fails the build until a human approves" (`015-license-allowlist.md:10`) is broken for jakarta.xml.bind-api 4.0.5 (F7).
- **TECHNOLOGY-010: PASS.** The license check is a separate tool, coupled into `check`, and the plugin version is pinned.
- **TECHNOLOGY-002: PASS.** The plugin version comes from the catalog. The probes used inline versions, which is allowed for probes and none were kept.

### 3. Spring Modulith
Not changed by this task.
- `ArchitectureTest.verify()` passes.
- `detectsAllBoundedContexts()` passes (`backend/apps/core-app/src/test/java/net/liqidator/app/core/ArchitectureTest.java:10-14`).
- No new module edges.

### 4. DDD
Not applicable: build-only change, no domain code touched.

### 5. Code quality
**F7, how jk1 actually behaves.** In `PomReader.groovy:217-239`:
- When `unionParentPomLicenses = false`, it reads licenses from the root POM only.
- If that POM declares none, it adds the licenses of **every** ancestor POM (`childPoms` is the whole parent chain, `collectChildGPaths:158-185`).

So the setting does not drop parent licenses. It falls back to a union of all ancestors, not to the nearest ancestor that declares licenses (the Maven effective-POM meaning). I compared the two over the whole graph and only one module's result changes:
- `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5`: own POM declares none; parent `jakarta.xml.bind-api-parent:4.0.5` declares only "Eclipse Distribution License - v 1.0".
- The grandparent `org.eclipse.ee4j:project:1.0.9` declares "Eclipse Public License v. 2.0" and GPL2 with CPE.
- The gate therefore sees [EPL-2.0, EDL, GPL-CPE] and passes it.
- The sister artifact jakarta.activation-api, which has the same EDL 1.0, needed a human approval.

**Filter coverage:**
- The filter covers every configuration of every project and the buildscript configurations, since they all end up in `data.configurations`.
- `importedModules` is not cleared, but no importers are configured, so this has no effect today.

**F8, stale results:** the snapshot records filters by class name only (`LicenseReportExtension:94-97`), and Gradle does not pick up a body change in a build-script class either. Probe results:

| Run | What changed | Report task |
|---|---|---|
| A | none (real filter) | ran |
| B | filter body made a no-op, class name kept | UP-TO-DATE, gate still FAILED on stale data |
| C | B plus `clean` | FROM-CACHE |
| D | body restored | UP-TO-DATE |
| E | D plus `clean` | FROM-CACHE |

The normalizer bundle and allowlist contents are tracked as inputs, so they are fine. The required command (`clean build --no-build-cache`) is not affected.

### 6. Test verification
- `./backend/gradlew -p backend clean build --no-build-cache`: **EXIT 0**, BUILD SUCCESSFUL, 57 tasks executed.
  - License tasks `checkLicense`, `verifyLicenseInventory` and `verifyPluginLicenseCoverage` all ran and passed.
  - `dependencies-without-allowed-license.json` is empty; 161 modules checked.
  - Tests: 2 run, 0 failures, 0 errors, 0 skipped (core-app ArchitectureTest). The other projects have no test sources.
- Probes, run in a throwaway copy (`~/rv6-probe`, since deleted) with `--write-locks --dependency-verification lenient`:

| Probe | Exit | Result |
|---|---|---|
| mysql | 1 | FAIL as required |
| mariadb testImplementation | 1 | FAIL as required |
| mariadb compileOnly | 1 | FAIL as required |
| caffeine drift | 1 | `verifyLicenseInventory` FAIL as required |
| Cache runs A–E | see F8 | |
| No-op filter, forced re-run | 0 | mysql passes, which proves the filter is what fails it |

- The working tree afterwards shows exactly the 5 ` M` files and `?? .claude/`. The diff stat is unchanged and the real repo was not edited.

### 7. Findings
| ID | Sev | Blocking | Status | Location | ADR / criterion | Evidence | Required correction |
|---|---|---|---|---|---|---|---|
| F1 | HIGH | yes→no | RESOLVED (the narrower ancestor problem is F7) | `backend/build.gradle.kts:145-150,157` | ARCH-010, TECH-015 | mysql probe fails; a no-op filter makes it pass; manifests and license files are cleared for all configurations, buildscript included | none |
| F2 | MEDIUM | no | UNRESOLVED (deferred) | `docs/licenses/inventory.csv` (e.g. line 40) | ARCH-010 evidence | the CSV renderer shows only the last license (`LicenseDataCollector.singleModuleLicenseInfo`); xml.bind-api is shown only as GPL-CPE | as deferred |
| F3 | LOW | no | UNRESOLVED (deferred) | `allowed-licenses.json:48,52` | TECH-015 | the new entries are also regexes with unescaped dots (`LicenseChecker` `==~`) | as deferred |
| F4 | LOW | no | UNRESOLVED (deferred) | `license-normalizer-bundle.json` (rule with `licenseUrlPattern` epl-v20) | TECH-015 | unchanged | as deferred |
| F5 | LOW | no | UNRESOLVED (deferred, accepted ruling) | `build.gradle.kts:153` | plan Step 3 | `buildScriptProjects` instead of `pluginLicenseAudit` | as deferred |
| F7 | HIGH | **yes** | NEW | `backend/build.gradle.kts:155`; jk1 `PomReader.groovy:217-239` | TECH-015 "fails … until a human approves"; human F1 policy; Done-when "every non-allowed dependency has a human approval row" | jakarta.xml.bind-api 4.0.5: parent declares only EDL 1.0 and the grandparent's umbrella EPL-2.0 makes it pass. The code comment on line 155 says "parent POM licenses only when the module's own POM has none", which does not describe this behaviour. | A human must decide. (a) Accept the all-ancestors union as the policy and record it. Or (b) implement nearest-declaring-ancestor semantics (for example, a filter that re-reads the parent chain for modules whose own POM declares nothing) and give the human jakarta.xml.bind-api 4.0.5 (EDL 1.0) for approval. Agents must not add the approval. Fix the comment on line 155 either way. |
| F8 | MEDIUM | no | NEW | `backend/build.gradle.kts:145-150,157`; `gradle.properties:1` (`caching=true`) | ARCH-010 (gate integrity) | probes A–E: a changed filter body leaves `generateLicenseReport` UP-TO-DATE or FROM-CACHE | Make the policy part of the task inputs, e.g. `tasks.named("generateLicenseReport") { inputs.property("licenseFilterPolicy", "<version tag, bumped on change>") }`, or disable caching / up-to-date checks for it. Fix the misleading comment on line 157. |
| F9 | LOW | no | NEW | `docs/README.md` "License gate" section | ARCH-010 record and docs | it does not say that only POM-declared licenses count (manifests and bundled LICENSE files are ignored) or how parent POMs are used | Add one line, consistent with the F7 decision. |

(F6 is the orchestrator's record of the human decision and is not reused here.)

### 8. Verdict
CHANGES_REQUIRED

I did not check whether the probes' versions match the plan (the Spring Boot BOM raised mysql to 26.10.0, mariadb to 3.5.11 and caffeine to 3.3.1; the license outcome is the same). I also did not re-review the parts round 1 already passed (verification metadata, lockfile contents). The probes added entries to the shared local Gradle build cache in `~/.gradle`; this is harmless, but because of F8 a future run with a changed filter could reuse them.
