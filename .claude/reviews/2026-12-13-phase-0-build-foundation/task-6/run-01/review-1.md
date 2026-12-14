## Task 6 (License gate) review
Baseline e324197 to 7a12cc6 on branch phase-0. The working tree has no uncommitted task changes. `git status` shows only `?? .claude/` before and after the review.

**Verdict: CHANGES_REQUIRED.** The gate lets a GPL-licensed module through (F1). Everything else is in order.

I ran every negative probe in a throwaway copy of the repo at WSL `/tmp/rev6` and deleted the copy afterwards. I never ran git checkout or stash, and nothing in the repository was touched. I read the jk1 3.1.6 sources (tag v3.1.6, commit a2031a2) to confirm how it matches licenses.

### 1. Acceptance criteria
- **Step 1, plugin pinned and all configurations covered: PASS.** `libs.versions.toml` pins `license-report = "3.1.6"` and has a plugin alias. `build.gradle.kts:140-142` sets `projects = allprojects` and `configurations = ALL`. The compileOnly probe (Step 7b) proves compileOnly is covered.
- **Step 2, allowlist and normalizer: PASS for the allowlist, but see F1 for the normalizer.** `allowed-licenses.json:3-26` lists exactly the eight SPDX ids. Every example name the plan asked for is mapped.
- **Step 3, plugin coverage: PASS, with a deviation.** There is no `pluginLicenseAudit` configuration. Instead `buildScriptProjects = arrayOf(project)` (`build.gradle.kts:141`) covers the plugin classpath. No later task uses `pluginLicenseAudit`, and the coverage is the same, so I accept the deviation. Probe: with the five approvals removed, checkLicense fails on aopalliance and antlr4-runtime, which reach the build only through plugins, and on the three plugin markers. So plugin dependencies go through the gate.
- **Step 4, plugin coverage report and check: PASS.** The report lists spring-boot-gradle-plugin, cyclonedx-gradle-plugin, gradle-license-report and their transitive dependencies. `verifyPluginLicenseCoverage` (`build.gradle.kts:147-158`) compares lock entries (group:name:version) with the CSV's first column, and all 78 entries are present. I checked its failure path by reading the code only. Forcing a lock entry that is missing from the report is not possible without breaking locking.
- **Step 5, first gate run fails and stops for the human: PASS.** It stopped for five modules. Logback passing is correct: logback 1.6.6 declares EPL-2.0 or LGPL-2.1-only.
- **Step 6, spring-core and junit-jupiter-api resolve to allowed ids: PASS.** spring-core 7.1.0 resolves to Apache-2.0 and junit-jupiter-api 6.1.3 to EPL-2.0.
- **Step 7a, mariadb as testImplementation: PASS.** Re-run: exit 1, naming `org.mariadb.jdbc:mariadb-java-client:3.5.11 - [LGPL-2.1-or-later]`. The Boot BOM lifts the requested 3.5.1 to 3.5.11.
- **Step 7b, mariadb as compileOnly: PASS.** Re-run: exit 1. The lock entry is `...=compileClasspath`.
- **Step 8, license evidence: PASS.** Re-run with caffeine added: checkLicense passes, then `verifyLicenseInventory FAILED` with "inventory.csv does not match", exit 1. The build is green when the inventory is current.
- **Step 9, docs: PASS.** `implementation-gaps.md:2-3` is updated, and the "do not merge dependency changes" line is kept.
- **Step 10, commit: PASS.** 7a12cc6 has the required message.
- **Done when: PASS on its literal terms.** Steps 4, 6 and 7 meet their expected results, every non-allowed dependency has an approval row, and the build is green. F1 still blocks.
- **Human approvals recorded exactly: PASS, with a caveat (F3).** `allowed-licenses.json:27-46` has five name and version entries and no license wildcards. The probe confirms that exactly these five need approval. `approvals.md` rows 17-22 match them. The caveat: jk1 treats the name and version strings as regular expressions, and the dots are not escaped.

### 2. ADR compliance
- **ARCHITECTURE-010: PARTIAL.**
  - Met: every configuration and the plugin classpath are gated, and the inventory file is recorded.
  - Violated: the rule "Do not auto-approve strong copyleft (GPL, AGPL, LGPL)". A GPL-2.0 module passes the gate (F1, `license-normalizer-bundle.json:55-57` together with how jk1 merges licenses).
  - The license evidence is incomplete (F2).
  - The "in CI" part is Task 8 and outside this review.
- **TECHNOLOGY-015: PARTIAL.**
  - Met: the allowlist is exact, approvals are per dependency and version and recorded in `approvals.md`, and the tool is jk1.
  - Violated: "Any other or unknown license … fails the build" does not hold for modules whose bundled license files merely mention Apache 2.0 (F1).
- **TECHNOLOGY-010: PASS.** The plugin version is pinned (catalog line 6, plugin alias at the end of `libs.versions.toml`). Checksums for the jk1 jar, module and pom files and the marker pom are in `verification-metadata.xml`. The required separate license check exists.
- **TECHNOLOGY-002: PASS.** The plugin version comes from the catalog via `alias(libs.plugins.license.report)` (`build.gradle.kts:19`). `verifyLocksMatchCatalog` also checks the new plugin marker.

### 3. Spring Modulith
Not affected: no application code changed. ArchitectureTest ran 2 tests with 0 failures in the clean build, so `verify()` and the module-detection test still pass.

### 4. DDD boundaries
Not applicable: build configuration only, no bounded context or project dependency changed.

### 5. Code quality
- The rules in the normalizer file are short and documented. Turning off jk1's default rules (`createDefaultTransformationRules=false`) correctly means that a bundle's name or URL does not act as an extra exact-match rule.
- The rule that matches on the EPL 2.0 URL (`https://www.eclipse.org/legal/epl-v20.html`) renames a license entry regardless of its name (F4).
- `org.gradle.parallel=false` is justified and documented.
- Typing the renderer and filter arrays explicitly is correct.

**How I checked every rule against the modules it affects** (comparing reports generated with and without the normalizer):
- Each rule maps a name that clearly means one license onto that license's id. Examples: the Apache 2.0 name variants (jackson, guava, spring, errorprone, awaitility, networknt, android-json, structurizr, tomlj and others), "Eclipse Public License v2.0" (junit), "Eclipse Public License v. 2.0" (jakarta), "The BSD 2-Clause License" (stax2), and "(Apache-2.0 OR EPL-2.0)" (bnd annotation, an either-or choice).
- The rules for "The MIT License", "BSD License 3" and "Mozilla Public License 2.0" match nothing today; the plan required them.
- Ambiguous names stay unmapped and fail closed: "BSD", "The BSD License", "EPL 2.0", "EDL 1.0" and "Public Domain".
- No rule, taken alone, approves a wrong license. The problem is jk1's merging, which F1 describes.

### 6. Tests run (all inside WSL)

| Command | Where | Exit | Result |
|---|---|---|---|
| `./backend/gradlew -p backend clean build --no-build-cache` | repo | 0 | BUILD SUCCESSFUL, 57 tasks executed; checkLicense, verifyLicenseInventory, verifyPluginLicenseCoverage, verifyLocksMatchCatalog, verifyProjectGraph and verifyPackageLayout ran; ArchitectureTest 2 tests, 0 failures, 0 errors; list of modules without an allowed license is empty |
| Step 7a probe (mariadb, testImplementation) | throwaway copy | 1 | fails as expected |
| Step 7b probe (mariadb, compileOnly) | throwaway copy | 1 | fails as expected |
| Step 8 probe (caffeine, inventory not updated) | throwaway copy | 1 | verifyLicenseInventory fails as expected |
| Five approvals removed | throwaway copy | 1 | exactly the five approved modules fail |
| mysql-connector-j added as testImplementation (GPL) | throwaway copy | **0** | **checkLicense passes: the gate fails open (F1)** |

### 7. Findings

**F1 — HIGH, blocking. The license gate approves a GPL-2.0 module.**
- **Where:** `backend/config/licenses/license-normalizer-bundle.json:55-57` (the "Apache License, Version 2.0" rule) together with `backend/build.gradle.kts:139-145` (filter setup). Violates ARCHITECTURE-010 ("do not auto-approve strong copyleft") and TECHNOLOGY-015 ("any other … license fails").
- **Evidence:** I added `testImplementation("com.mysql:mysql-connector-j:9.1.0")` (locked as 26.10.0) to `bc/users`, and `checkLicense` exits 0. Its licenses in the check JSON are `Apache-2.0` and "The GNU General Public License, v2 with Universal FOSS Exception, v1.0". The Apache-2.0 entry comes from the jar's own LICENSE file, which mentions bundled Apache components at lines 1367 and 1562.
- **Why it happens:**
  - jk1 gives a license name to any LICENSE, NOTICE, README, COPYING or ABOUT file in a jar that contains the text "Apache License, Version 2.0". The Eclipse 2.0 text is detected the same way.
  - The normalizer then maps that name to Apache-2.0. Its rules cannot tell which source a name came from.
  - The checker accepts a module if any one of its licenses is allowed. That set is the union of the POM, the jar manifest and these detected file licenses.
  - So any copyleft jar that bundles Apache-licensed code passes.
- **Same gap from two other sources:** the manifest's Bundle-License entries, and licenses inherited from a parent POM (jk1 merges them in by default, `unionParentPomLicenses = true`).
- **What currently relies on it:** only `org.cyclonedx:cyclonedx-gradle-plugin:3.6.1`, whose POM declares no license.
- **Required correction:** stop licenses detected from bundled files from counting toward the gate. For example, add a `DependencyFilter` before the normalizer that clears each module's `licenseFiles`. Then decide on manifest and parent-POM licenses.
- **Expected consequence:** cyclonedx-gradle-plugin 3.6.1 will then fail. Bring it to the human for approval; an agent must not add it.
- **Regression check:** add the mysql-connector-j probe, which must fail, to the plan's negative checks.

**F2 — MEDIUM, not blocking. The inventory hides which licenses a module was cleared under.**
- **Where:** `docs/licenses/inventory.csv` and `build.gradle.kts:144` (`CsvReportRenderer`). Relates to ARCHITECTURE-010 "Record license evidence".
- **Evidence:** the CSV renderer writes only one license per module (the last one), and it has no option to write all of them. So the inventory records logback and jna as LGPL and the jakarta APIs as "GPL w/ CPE", without the EPL-2.0 or Apache-2.0 alternatives that let them pass.
- **Required correction:** keep an inventory with every license per module, for example `JsonReportRenderer(..., false)`, or copy the check-license JSON instead.

**F3 — LOW, not blocking. Approval entries are regular expressions.**
- **Where:** `backend/config/licenses/allowed-licenses.json:28-46`. Relates to the human-approval scope in TECHNOLOGY-015.
- **Evidence:** `LicenseChecker` matches name and version with a regex. Unescaped dots match any character, so "1.0" also matches "100". The approvals are also not limited to build-only configurations, which jk1 cannot do.
- **Required correction:** escape the dots (for example `"1\\.0"`, `"org\\.antlr:antlr4-runtime"`). Optionally note in `approvals.md` that an approval applies in every configuration.

**F4 — LOW, not blocking. The EPL 2.0 URL rule renames regardless of license name.**
- **Where:** `backend/config/licenses/license-normalizer-bundle.json:99-102`. Relates to TECHNOLOGY-015.
- **Evidence:** jk1 applies a rule when the name or the URL matches. Any license entry with that URL becomes EPL-2.0, whatever its name. Today it only affects junit, logback and sisu, all correctly.
- **Required correction:** none required. Optionally add a short note in the bundle or the README.

**F5 — LOW, not blocking. The plan's interface is not delivered as written.**
- **Where:** plan lines 246, 253, 262 and 265, against `build.gradle.kts:141`.
- **Evidence:** there is no `pluginLicenseAudit` configuration and `settings.gradle.kts` is unchanged. The executor ruled this way, and the coverage is equivalent.
- **Required correction:** update the plan text, or have the human approve the deviation.

**Executor rulings:** all accepted, including parallel off, the probe-revert method, the Step 8 dependency choice, mustRunAfter, and leaving the docs unchanged. On the normalizer ruling, the rules themselves are sound; the problem is the gap in F1.

### 8. Verdict
CHANGES_REQUIRED

I did not trigger the plugin-coverage check's failure path (code review only), did not check CI (Task 8), and did not run a probe for the parent-POM path. A GPL dependency would pass `./gradlew build` today until F1 is fixed.
