# Phase 0: Build Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `./gradlew build` runs green and enforces the architecture rules, dependency locking, CycloneDX SBOMs and protobuf compatibility, offers an on-demand license gate (`./gradlew licenseGate`) that CI reports on (ARCHITECTURE-010, revised and accepted 2026-12-13), so that, once CI exists, dependency changes can be merged again.

**Architecture:** No new application code. One existing endpoint is removed (Task 5). Everything else is Gradle configuration in `backend/`. The root `check` lifecycle runs every verification except the license gate, which runs on demand as `./gradlew licenseGate` (ARCHITECTURE-010 §1); a CI pipeline (Task 8) calls `./gradlew build` and reports `licenseGate`.

**Tech Stack:** Java 25 (Temurin), Gradle 9.x wrapper, Spring Boot / Spring Modulith (versions from `backend/gradle/libs.versions.toml`), CycloneDX Gradle plugin. `com.github.jk1.dependency-license-report` (license check), `buf` via Docker (protobuf compatibility), GitHub Actions (CI).

**Spec:** the accepted ADRs in `docs/adr/` (see §Traceability), `docs/implementation-gaps.md`, `docs/open-questions.md`, and the ADR compliance audit of 2026-12-13. The audit's findings are carried into §Traceability and §Blocked decisions.

## Decisions (human, 2026-12-13)

| ID | Decision | Recorded in |
|---|---|---|
| D1 | CI now, on GitHub Actions (Task 8) | none needed: ARCHITECTURE-010/011 and TECHNOLOGY-010 already require CI |
| D2 | "Copyleft" in ARCHITECTURE-010 means strong copyleft (GPL, AGPL, LGPL); EPL-2.0/MPL-2.0 pass through the TECHNOLOGY-015 allowlist | `docs/adr/architecture/010-oss-licenses-sbom.md` §Rules |
| D3 | License tool: jk1 dependency-license-report. Proto tool: buf | `docs/adr/technology/015-license-allowlist.md` §Rules, `docs/adr/technology/008-grpc-protobuf.md` §Rules |
| D4 | Build logic stays in the root `build.gradle.kts` until Phase 2 adds Flyway/Testcontainers conventions | this plan |

## Global Constraints

- **Binding ADRs:** statuses "Accepted", "Accepted direction" and "Accepted as tooling direction" are all binding (the strictest reading). "Proposed" ADRs (TECHNOLOGY-012, IDENTITY-004) are not binding.
- **Packages:** base package `net.liqidator.app`; core `net.liqidator.app.core.<bc>`; BFF `net.liqidator.app.bff` (ARCHITECTURE-004).
- **Versions:** "Subprojects declare only needed dependencies by aliases; no local versions." Plugin versions and the Java version also come from the catalog (TECHNOLOGY-002).
- **Java:** toolchain Java 25, vendor Temurin (TECHNOLOGY-001).
- **License policy:** auto-allowed licenses, exactly: Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, EPL-2.0, ISC, CC0-1.0, MPL-2.0 (TECHNOLOGY-015, ARCHITECTURE-010 as clarified). **Agents never add license approvals.**
- **Plugins:** pin reviewed plugin versions (TECHNOLOGY-010). Plugins and their transitive dependencies go through the same license gate (ARCHITECTURE-010).
- **Project edges:** encode only what the ADRs state:
  - BC → BC allowed (ARCHITECTURE-006), except `:bc:users → :bc:identity` (IDENTITY-005: "Users must never depend on Identity").
  - BC → BFF forbidden.
  - BFF → BC projects forbidden (ARCHITECTURE-006).
  - Any project → `:contracts:*` allowed (TECHNOLOGY-008).
- **No new deployables:** never create a new BC, service or deployable (ARCHITECTURE-003).
- **Notifications BC:** do not change it.
- **Branch:** all work happens on branch `phase-0`. Nothing merges to `main` until Tasks 6–8 pass. Plugins added in Tasks 1–3 are license-checked retroactively by Task 6.
- **Commands:** all Gradle commands run inside WSL: `wsl.exe -d Ubuntu-24.04 -- bash -lc 'cd ~/projects/liqidator.net/backend && ./gradlew <args>'`.
- **Commits:** end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Modulith verify with zero modules.** If the BC jars aren't scanned, `verify()` passes while checking nothing. Expected: a test fails unless exactly users, identity, authorization and notifications are detected (Task 1).
2. **First license run.** Logback (EPL-1.0/LGPL-2.1, pulled in by Spring Boot) and the JDK (GPL-2.0 with Classpath Exception) aren't on any allowlist. Expected: `licenseGate` fails, and the implementer stops and reports the list to the human (Tasks 1, 6).
3. **License name variants and dual licenses.** These must normalize to SPDX ids instead of failing as "unknown". Expected: spring-core and junit-jupiter-api resolve to an allowed id (Task 6).
4. **Plugin dependencies escaping the gate.** A plugin's transitive dependency with a non-allowed license must fail `licenseGate` just like an application dependency (Task 6).
5. **Stale lock files or a stale license inventory.** A catalog bump without re-locking must fail the build (Task 2); a dependency change without regenerating `docs/licenses/inventory.csv` must fail `licenseGate` (Task 6).
6. **Local build independence.** A dependency with a non-allowed license must not break `./gradlew build` (ARCHITECTURE-010 §1); only `licenseGate` fails (Task 6).

---

### Task 0: Repository and toolchain (human steps)
**Status: DONE** (human, 2026-12-13; verified: Temurin 25.0.5.1, Gradle 9.9.4, Docker 29.10.1, `main` = 60c3e00).
**ADRs:** TECHNOLOGY-001

- [x] **Step 1:** In WSL: `cd ~/projects/liqidator.net && git init -b main`.
- [x] **Step 2:** In the parent repo, add `liqidator.net/` to `~/projects/.gitignore`. That's your repo, so you decide how to commit it.
- [x] **Step 3:** Install SDKMAN, then `sdk install java <latest 25.x>-tem` and `sdk install gradle` (latest 9.x; used once, to create the wrapper).
- [x] **Step 4: Verify.** `java -version && gradle --version && docker info --format '{{.ServerVersion}}'`. Expected: Temurin 25, Gradle 9.x, a Docker server version.
- [x] **Step 5:** `git add -A && git commit -m "Import architecture scaffold and ADRs"`, then `git switch -c phase-0`.

**Done when:** `main` holds the imported scaffold, you are on `phase-0`, and Step 4 prints the three versions.

---

### Task 1: Wrapper, catalog-only versions, toolchain, green build
**Status: DONE**, approved by human 2026-12-13. Commit 2dd106e; clean build green, ArchitectureTest 2/2.
**ADRs:** TECHNOLOGY-001, -002, -003, -004; ARCHITECTURE-004, -007, -010

**Files:**
- Create: `backend/gradlew`, `backend/gradlew.bat`, `backend/gradle/wrapper/gradle-wrapper.jar`, `backend/gradle/wrapper/gradle-wrapper.properties`, `docs/licenses/approvals.md`
- Modify: `backend/gradle/libs.versions.toml`, `backend/build.gradle.kts`
- Test: `backend/apps/core-app/src/test/java/net/liqidator/app/core/ArchitectureTest.java`
- Docs: `README.md`, `docs/implementation-gaps.md`

**Interfaces:**
- Produces: `./gradlew build` works; catalog plugin alias `libs.plugins.spring.boot`; catalog version `java`; root `check` exists for later tasks to hook into; `docs/licenses/approvals.md` with a "Build toolchain" table.

- [x] **Step 1: Check versions (TECHNOLOGY-003, root `README.md`).**
  - Confirm on Maven Central that `spring-boot-dependencies:4.2.0` and `spring-modulith-bom:2.2.0` exist, and that Modulith's compatibility table pairs them.
  - Confirm on spring.io/projects that both lines are still in OSS support today.
  - Search GitHub Security Advisories and NVD for open advisories on both versions and on the chosen Gradle version.
  - If anything fails, pick the latest supported patch and report the change to the human before going on.
  - Record the result as a comment in `libs.versions.toml`, next to each version: `# supported until <date>; advisories checked 2026-MM-DD`.
- [x] **Step 2: Create the wrapper.**
  - Run `gradle wrapper --gradle-version <latest 9.x> --distribution-type bin --gradle-distribution-sha256-sum <sha from gradle.org/release-checksums>`.
  - Then check that the `sha256sum` of `gradle-wrapper.jar` equals the published `gradle-<v>-wrapper.jar.sha256`.
  - Expected: the checksums match, and `distributionSha256Sum` is present.
- [x] **Step 3: All versions from the catalog (TECHNOLOGY-002).**
  - Add `[plugins] spring-boot = { id = "org.springframework.boot", version.ref = "spring-boot" }` and, at the root, use `alias(libs.plugins.spring.boot) apply false`.
  - Set the toolchain to `JavaLanguageVersion.of(libs.versions.java.get().toInt())` and `vendor = JvmVendorSpec.ADOPTIUM` (TECHNOLOGY-001).
  - Expected: `grep -rnE '(version\s*[("]|:[0-9]+\.[0-9]+|JavaLanguageVersion\.of\([0-9])' backend --include=*.kts` finds nothing.
- [x] **Step 4: Write the failing module-detection test** (ARCHITECTURE-004, -007; TECHNOLOGY-004). The exact set of four also forces a test change, and therefore the ARCHITECTURE-003 question, whenever a BC is added:

```java
@Test void detectsAllBoundedContexts() {
    var names = ApplicationModules.of(CoreApplication.class).stream()
        .map(m -> m.getIdentifier().toString())   // or getName(), per the resolved Modulith version
        .collect(Collectors.toSet());
    assertThat(names).containsExactlyInAnyOrder("users", "identity", "authorization", "notifications");
}
```

- [x] **Step 5: Run it.** `./gradlew :apps:core-app:test`. Expected: `detectsAllBoundedContexts` and `verify` both pass. If detection fails, fix the scanning, not the assertion.
- [x] **Step 6: Record the toolchain (ARCHITECTURE-010, TECHNOLOGY-001).**
  - Create `docs/licenses/approvals.md` with a "Build toolchain" table: `| component | version | license | source | approved by | date |`.
  - Rows: Temurin JDK (GPL-2.0-with-Classpath-exception) and Gradle (Apache-2.0).
  - **Stop:** the JDK license isn't on the allowlist, so a human fills in "approved by" before the commit.
- [x] **Step 7: Full build.** `./gradlew build`. Expected: `BUILD SUCCESSFUL` and both boot jars in `apps/*/build/libs`.
- [x] **Step 8: Docs.**
  - `README.md`: remove "Gradle wrapper … remain to be added".
  - `implementation-gaps.md`: wrapper done; "CI enforcement: Task 8".
- [x] **Step 9: Commit.** `git add backend docs README.md && git commit -m "Add wrapper, catalog-only versions, Temurin 25 toolchain, BC detection test"`

**Done when:** Steps 2, 3, 5 and 7 meet their expected results, and the JDK row is human-approved.

---

### Task 2: Dependency locking and verification metadata
**Status: DONE**, approved after independent review 2026-12-13 (APPROVED WITH NON-BLOCKING FINDINGS L1–L4, see ledger). Commit 37498be; re-verified: clean build green, ArchitectureTest 2/2.
**ADRs:** TECHNOLOGY-002, ARCHITECTURE-010

**Files:**
- Modify: `backend/build.gradle.kts`
- Create (generated): `backend/**/gradle.lockfile`, `backend/buildscript-gradle.lockfile`, `backend/gradle/verification-metadata.xml`
- Docs: `docs/implementation-gaps.md`, `docs/README.md`

**Interfaces:**
- Consumes: the build from Task 1.
- Produces: task `resolveAndLockAll` (run with `--write-locks`). The documented procedure for changing dependencies, which every later task follows: change the catalog → `resolveAndLockAll --write-locks` → `--write-verification-metadata sha256 build` → (from Task 6 on) `updateLicenseInventory`.

- [x] **Step 1: Turn on locking.**
  - `allprojects { dependencyLocking { lockAllConfigurations() } }`, plus `resolveAndLockAll` as in the Gradle user guide ("Locking all configurations at once").
  - Root `buildscript { configurations.classpath { resolutionStrategy.activateDependencyLocking() } }`.
- [x] **Step 2: Write the locks.** `./gradlew resolveAndLockAll --write-locks`. Expected: a `gradle.lockfile` in every subproject, and `buildscript-gradle.lockfile` at the root.
- [x] **Step 3: Write the checksums.** `./gradlew --write-verification-metadata sha256 build`, then a plain `./gradlew build`. Expected: both pass, and `verification-metadata.xml` exists.
- [x] **Step 4: Negative check (do not commit).** Bump `spring-modulith` in the catalog to another existing version, then run `./gradlew build`. Expected: FAIL with a lock-state (or verification) error naming spring-modulith. Revert with `git checkout backend/gradle/libs.versions.toml`.
- [x] **Step 5: Docs.**
  - `implementation-gaps.md`: locking and verification done.
  - `docs/README.md`: add a "Changing dependencies" line with the procedure from the Interfaces block.
- [x] **Step 6: Commit.** `git add backend docs && git commit -m "Lock all configurations including buildscript; record checksums"`

**Done when:** Steps 2–4 meet their expected results.

---

### Task 3: CycloneDX SBOMs (per-project and combined)
**Status: DONE**, approved by human 2026-12-13 ("go on with task 3") after independent review (APPROVED WITH NON-BLOCKING FINDINGS; M1, L1, L2 fixed in 0f16763, L3/L4 deferred, see ledger). Commits ca0b57f, 0f16763; re-verified: clean build green, ArchitectureTest 2/2.
**ADRs:** TECHNOLOGY-010, ARCHITECTURE-010

**Files:**
- Modify: `backend/gradle/libs.versions.toml` (`[plugins] cyclonedx`), `backend/build.gradle.kts`
- Regenerate: locks and checksums (Task 2 procedure)
- Docs: `docs/README.md`, `docs/implementation-gaps.md`

**Interfaces:**
- Produces: per-project SBOMs plus a combined one. Record the actual output path in `docs/README.md` (referred to below as `<aggregate>`). Root `build` depends on the task that generates them.

- [x] **Step 1: Add the plugin.** `org.cyclonedx.bom`, latest release, pinned in the catalog. Apply it at the root and configure per-project ("direct") and combined ("aggregate") output, including transitive dependencies of every resolvable configuration. Hook it into `build`.
- [x] **Step 2: Re-lock and re-checksum** (Task 2 procedure).
- [x] **Step 3: Verify the content.** Run `./gradlew build`, then:
  - `grep -o 'pkg:maven/org.springframework/spring-core@[^"]*' <aggregate>` shows the locked version.
  - `grep -o 'pkg:maven/ch.qos.logback/logback-core@[^"]*' <aggregate>` finds it, which proves transitive dependencies are included.
  - `grep -o 'pkg:maven/net.liqidator.app/[a-z-]*' <aggregate> | sort -u` lists all 8 projects.
- [x] **Step 4: Docs.**
  - `docs/README.md`: the SBOM path.
  - `implementation-gaps.md`: SBOM generation done; "store as CI artifact / compare changes: Task 8".
- [x] **Step 5: Commit.** `git add backend docs && git commit -m "Generate per-project and aggregate CycloneDX SBOMs on build"`

**Done when:** all three greps in Step 3 succeed.

---

### Task 4: Structural rules (project graph and package layout)
**Status: DONE**, approved by human 2026-12-13 ("commit F1, mark 4 done") after review-fix loop run-01 (review 1 APPROVED WITH NON-BLOCKING FINDINGS; F1 made blocking by human and fixed in 0a050a5; review 2 APPROVED WITH NON-BLOCKING FINDINGS, F2-F7 deferred). Commits eb629fd, 0a050a5; re-verified: clean build green, ArchitectureTest 2/2.
**ADRs:** ARCHITECTURE-004, -006, -007, -008, -011; IDENTITY-005

**Files:**
- Modify: `backend/build.gradle.kts`
- Docs: `docs/implementation-gaps.md`

**Interfaces:**
- Produces: tasks `verifyProjectGraph` and `verifyPackageLayout` (group `verification`); root `check` depends on both.

- [x] **Step 1: Show the gap first.** Temporarily add `implementation(project(":bc:users"))` to `bff/gateway/build.gradle.kts`. Run `./gradlew build`. Expected right now: PASS, which shows nothing catches it yet. Keep the change for Step 3.
- [x] **Step 2: Implement `verifyProjectGraph`.**
  - Collect `(project.path, ProjectDependency.path)` over every configuration of every subproject.
  - Fail with a `GradleException` that lists each forbidden edge and the ADR it breaks.
  - Also fail if any project's `projectDir` lies outside `rootDir` (ARCHITECTURE-008: frontends stay outside the build).
  - The rule, encoding only what the ADRs say:

```kotlin
val forbiddenBcEdges = setOf(":bc:users" to ":bc:identity")              // IDENTITY-005
fun edgeAllowed(from: String, to: String) = when {
    to == ":platform" || to.startsWith(":contracts:") -> true            // TECHNOLOGY-002, -008
    to.startsWith(":apps:") -> false                                     // deployables are never libraries
    from.startsWith(":bc:") -> to.startsWith(":bc:") && (from to to) !in forbiddenBcEdges // ARCHITECTURE-006
    from.startsWith(":bff:") || from == ":apps:bff-app" -> to.startsWith(":bff:")         // ARCHITECTURE-006
    from == ":apps:core-app" -> to.startsWith(":bc:")                    // ARCHITECTURE-007
    else -> false                                                        // new project kinds need a rule first
}
```

- [x] **Step 3: Run with the forbidden edge in place.** `./gradlew verifyProjectGraph`. Expected: FAIL naming `:bff:gateway -> :bc:users`. Revert the change.
- [x] **Step 4: BC direction checks.**
  - Temporarily add `:bc:identity → :bc:users`: expected PASS.
  - Add `:bc:authorization → :bc:users`: expected PASS (ARCHITECTURE-006 allows BC → BC).
  - Add `:bc:users → :bc:identity`: expected FAIL citing IDENTITY-005.
  - Revert all three.
- [x] **Step 5: Implement `verifyPackageLayout` (ARCHITECTURE-004).** For every `.java` file under `src/*/java` of each project:
  - `:bc:<x>` → the path starts with `net/liqidator/app/core/<x>/`.
  - `:bff:*` and `:apps:bff-app` → `net/liqidator/app/bff/`.
  - `:apps:core-app` → `net/liqidator/app/core/`, and not inside any `core/<bc>/` directory of an existing BC.

  Fail with a list of offending files.
- [x] **Step 6: Negative check.** Temporarily create `bc/users/src/main/java/net/liqidator/app/core/identity/Stray.java`. Expected: `verifyPackageLayout` fails naming that file. Delete it.
- [x] **Step 7: Full build.** `./gradlew build`. Expected: `BUILD SUCCESSFUL`.
- [x] **Step 8: Docs.** `implementation-gaps.md`: the graph and package rules are enforced in the build.
- [x] **Step 9: Commit.** `git add backend docs && git commit -m "Fail build on forbidden project edges and misplaced packages"`

**Done when:** Steps 3, 4 and 6 fail and pass exactly as expected, and Step 7 is green.

---

### Task 5: Remove the unauthenticated BFF endpoint
**Status: DONE**, approved by human 2026-12-13 ("approved") after review-fix loop run-01 (APPROVED WITH NON-BLOCKING FINDINGS, 0 fix rounds; F1 to Task 6, F2/F3 to Phase 4/7). Commit edb424c; re-verified: clean build green, ArchitectureTest 2/2, BFF /api/status 404.
**ADRs:** ARCHITECTURE-005 ("Authenticate and authorize both public and private endpoints"), ARCHITECTURE-012

**Files:**
- Delete: `backend/apps/bff-app/src/main/java/net/liqidator/app/bff/StatusController.java`
- Docs: `docs/implementation-gaps.md`

- [x] **Step 1: Check it exists.** `grep -rn '@GetMapping\|@RequestMapping\|@RestController' backend/apps/bff-app/src backend/bff` lists `StatusController`.
- [x] **Step 2: Delete it.** Delete `StatusController.java`. `ChannelGateway` stays; it's still a bean.
- [x] **Step 3: Verify.** Run the grep from Step 1 again (expected: no output), then `./gradlew build` (expected: green).
- [x] **Step 4: Docs.** `implementation-gaps.md`: "BFF exposes no endpoints until Phase 4 authentication (ARCHITECTURE-012). Health probes are to be decided in Phase 7."
- [x] **Step 5: Commit.** `git commit -am "Remove unauthenticated /api/status (ARCHITECTURE-005)"`

**Done when:** the Step 3 grep returns nothing and the build is green.

---

### Task 6: License gate
**Status: DONE**, approved by human 2026-12-13 ("approved") after review-fix loop run-01 (3 fix rounds; final review APPROVED WITH NON-BLOCKING FINDINGS; F2-F5, F12 index done, F13 to Task 8, F14 to Task 8/Phase 7 decision). Commits 7a12cc6 and the follow-up remediation commit; verified: strict empty-cache `clean build licenseGate` green, ArchitectureTest 2/2.
**ADRs:** ARCHITECTURE-010, TECHNOLOGY-015, TECHNOLOGY-010 ("couple with separate license verification")

**Files:**
- Modify: `backend/gradle/libs.versions.toml`, `backend/build.gradle.kts`, `backend/settings.gradle.kts` (adds `gradlePluginPortal()` to `dependencyResolutionManagement`)
- Create: `backend/config/licenses/allowed-licenses.json`, `backend/config/licenses/license-normalizer-bundle.json`, `docs/licenses/inventory.csv`
- Modify: `docs/licenses/approvals.md` (add a "Dependency approvals" table)
- Docs: `docs/implementation-gaps.md`, `docs/open-questions.md`

**Interfaces:**
- Consumes: the locked graph (Task 2) and the root buildscript classpath.
- Produces: tasks `checkLicense`, `updateLicenseInventory` and `verifyLicenseInventory`; aggregate task `licenseGate` (group verification) depends on `checkLicense`, `verifyPluginLicenseCoverage` and `verifyLicenseInventory`; root `check` depends on no license task (ARCHITECTURE-010 §1). Root configuration `pluginLicenseAudit`.

- [x] **Step 1: Add the plugin.**
  - Pin the license-report plugin in the catalog and apply it at the root over the root and all subprojects.
  - Set `configurations` to **all resolvable configurations**, including `compileOnly`, `annotationProcessor` and the test configurations (ARCHITECTURE-010: everything that "enters builds").
- [x] **Step 2: Write the allowlist.**
  - `allowed-licenses.json`: exactly the eight SPDX ids from Global Constraints, and nothing else.
  - Normalizer bundle: map the common long names to those ids, for example "The Apache Software License, Version 2.0", "Apache License, Version 2.0", "The MIT License", "BSD License 3", "Eclipse Public License v2.0", "Mozilla Public License 2.0".
- [x] **Step 3: Cover the plugins.**
  - Create a root configuration `pluginLicenseAudit`.
  - Fill it with every module in the resolved root `buildscript.configurations["classpath"]`, as non-transitive dependencies (the classpath already holds the full transitive closure).
  - Include it in the license report. Locking and checksums cover it through Task 2.
- [x] **Step 4: Verify plugin coverage.** Run `./gradlew generateLicenseReport`. Expected: the report lists `spring-boot-gradle-plugin`, `cyclonedx-gradle-plugin`, the license-report plugin itself and at least one of their transitive dependencies. Then add a check that fails if any module in `buildscript-gradle.lockfile` is missing from `pluginLicenseAudit`.
- [x] **Step 5: First gate run, expected to fail.**
  - Run `./gradlew checkLicense`. Expected: FAIL, with Logback and others reported.
  - **Stop. Give the human the list of failing dependencies and their licenses. Don't add approvals, exclude configurations or swap dependencies to get around it.**
  - Each human approval becomes a `moduleName`/`moduleVersion` entry, plus a row in the "Dependency approvals" table: `| dependency | version | license | reason | approved by | date |` (TECHNOLOGY-015).
- [x] **Step 6: Dual-licensed modules.** Confirm in the report that `spring-core` and `junit-jupiter-api` resolve to allowed ids. If a module whose license list includes an allowed id is still rejected, fix the normalizer, not the allowlist.
- [x] **Step 7: Negative checks (do not commit).** Run each with `--write-locks --dependency-verification lenient`:
  - (a) `testImplementation("org.mariadb.jdbc:mariadb-java-client:3.5.1")` in `bc/users`. Expected: `licenseGate` FAILs naming mariadb-java-client, and `./gradlew build` with the same change is green.
  - (b) The same artifact as `compileOnly`. Expected: the same.

  Revert by restoring file backups (not `git checkout backend`, which would discard uncommitted work).
- [x] **Step 8: Save license evidence (ARCHITECTURE-010 "Record license evidence").**
  - `updateLicenseInventory` copies the CSV report to `docs/licenses/inventory.csv`.
  - `verifyLicenseInventory` fails if they differ.
  - Run `updateLicenseInventory`, then `./gradlew build licenseGate`. Expected: green.
  - Then add an unrelated allowed test dependency without updating the inventory. Expected: `licenseGate` FAILs on `verifyLicenseInventory`; `./gradlew build` stays green. Revert.
- [x] **Step 9: Docs.**
  - README "License gate" section: run `./gradlew licenseGate` when changing dependencies and before a release; it is not part of `build`.
  - `implementation-gaps.md`: license gate on demand, plugins covered; CI reporting in Task 8; release enforcement not implemented yet (no release pipeline, Phase 7). Remove the "do not merge dependency changes" line (ARCHITECTURE-010 §1 lets dependencies in without prior approval).
- [x] **Step 10: Commit.** `git add backend docs && git commit -m "Enforce license policy on all configurations and plugin classpath; record inventory"`

**Done when:**
- Steps 4, 6 and 7 meet their expected results.
- Every non-allowed dependency currently in the graph has a human approval row.
- `./gradlew build` and `./gradlew licenseGate` are both green.

---

### Task 7: Protobuf contract checks
**Status: DONE**, approved by human 2026-12-14 ("yes") after review-fix loop run-01 (APPROVED WITH NON-BLOCKING FINDINGS, 0 fix rounds; ARCHITECTURE-011 and TECHNOLOGY-002 PARTIAL accepted; F1/F3 to Task 8, F2 deferred, F4 human decision before Phase 4). Commit 69ed8d5; verified: clean build green incl. verifyProtoContracts, ArchitectureTest 2/2.
**ADRs:** ARCHITECTURE-011 ("protobuf compatibility"), TECHNOLOGY-008 ("backward-compatible field numbers, reserve removed fields"), ARCHITECTURE-010

**Files:**
- Create: `contracts/integration/proto/buf.yaml`
- Modify: `backend/build.gradle.kts` (task `verifyProtoContracts`, an `Exec` running `docker run --rm -v <repo>:/w bufbuild/buf@sha256:<pinned digest> …`), `docs/licenses/approvals.md` ("Build toolchain": buf, Apache-2.0)

- [x] **Step 1:** In `buf.yaml`, configure the module `contracts/integration/proto` with the `STANDARD` lint rules and `FILE` breaking rules.
- [x] **Step 2: Add `verifyProtoContracts` and make `check` depend on it.** It runs:
  - `buf lint`
  - `buf breaking --against '.git#branch=main,subdir=contracts/integration/proto'`
- [x] **Step 3: Run it.** `./gradlew verifyProtoContracts`. Expected: PASS, or lint findings on `users.proto`, which get fixed only if no field number or name changes.
- [x] **Step 4: Negative check (do not commit).** Change `string user_id = 1;` to `= 3;` in `users.proto`. Expected: FAIL from buf breaking. Revert.
- [x] **Step 5: Docs and commit.** `implementation-gaps.md`: proto checks enforced. Then commit.

**Done when:** Step 4 fails as expected and `./gradlew build` is green.

---

### Task 8: CI pipeline (GitHub Actions)
**ADRs:** ARCHITECTURE-010 ("CI generates reports, preserves evidence"), ARCHITECTURE-011 ("on pull requests"), TECHNOLOGY-010 ("store SBOM as CI artifact, compare changes")

**Prerequisite (human):** a GitHub repository for `liqidator.net`, added as `origin`, with `main` pushed. Creating and pushing is your call; the agent doesn't do it.

**Files:**
- Create: `.github/workflows/build.yml`
- Modify: `docs/licenses/approvals.md` ("Build toolchain": `actions/checkout`, `actions/setup-java`, `actions/upload-artifact`, each pinned by commit SHA, with its license)
- Docs: `docs/implementation-gaps.md`

- [ ] **Step 1: Write the workflow.** Triggers: `pull_request` and `push` to `main`. One job on `ubuntu-latest`:
  - Checkout with `fetch-depth: 0` (buf breaking needs `main`).
  - Temurin 25 setup.
  - `backend/gradlew -p backend build`.
  - `backend/gradlew -p backend licenseGate` with `continue-on-error: true`; upload `backend/build/reports/dependency-license/` as artifact `license-report`; append the modules from `dependencies-without-allowed-license.json` to `$GITHUB_STEP_SUMMARY` (none -> "no license findings").
  - Upload `<aggregate>` as artifact `sbom`.
- [ ] **Step 2: Compare SBOMs (pull requests only).**
  - `git worktree add ../base origin/main`.
  - Build the base SBOM there with `gradlew -p ../base/backend cyclonedxBom`.
  - `diff <(jq -r '.components[].purl' base.json | sort) <(jq -r '.components[].purl' <aggregate> | sort)` appended to `$GITHUB_STEP_SUMMARY`.

  This uses no third-party actions.
- [ ] **Step 3: Positive run.** Push `phase-0` and open a PR. Expected: the job is green, the `sbom` and `license-report` artifacts exist, and the summary shows the SBOM difference against `main` and "no license findings".
- [ ] **Step 4: Negative run.** In a throwaway PR, add `testImplementation("org.mariadb.jdbc:mariadb-java-client:3.5.1")` (re-locked). Expected: the job stays green, the summary lists mariadb-java-client as a license finding, and the `license-report` artifact contains it. Close the PR without merging.
- [ ] **Step 5: Docs.** In `implementation-gaps.md`, mark CI license reporting done.
- [ ] **Step 6: Commit.** `git add .github docs && git commit -m "CI: build, license report, SBOM artifact and diff on PRs"`

**Done when:** Step 3 is green and Step 4 reports mariadb-java-client as a license finding while the job stays green.

---

## Traceability (accepted ADR → where it is enforced)

| ADR | Phase 0 enforcement | Later phase (constraint carried there) |
|---|---|---|
| ARCHITECTURE-001 | — | Phase 2: schema/role isolation test (TECHNOLOGY-014) |
| ARCHITECTURE-002 | Task 4 (BFF can't compile against BCs) | Phase 4: review that the BFF holds no domain state |
| ARCHITECTURE-003 | Global Constraints; Task 1 Step 4 (exact BC set) | every phase |
| ARCHITECTURE-004 | Task 1 Step 4, Task 4 Steps 5–6 | — |
| ARCHITECTURE-005 | Modulith `verify()` (Task 1); Task 5 | Phase 4: authenticated endpoints |
| ARCHITECTURE-006 | Task 4 Steps 2–4; Modulith cycle check (Task 1) | Phase 4: gRPC between deployables |
| ARCHITECTURE-007 | Task 1 Steps 4–7; Task 4 | — |
| ARCHITECTURE-008 | Task 4 Step 2 (projects inside `rootDir`) | Phase 8 |
| ARCHITECTURE-009, TECHNOLOGY-011 | — | Phase 5 |
| ARCHITECTURE-010 | Tasks 1 (Step 6), 2, 3, 6 (on-demand gate); Task 8 CI reporting | Phase 7: release pipeline runs `licenseGate` and blocks on findings |
| ARCHITECTURE-011 | Tasks 1, 4, 6, 7; Task 8 for "on pull requests" | Phase 4: HTTP contract checks (no HTTP contract exists yet) |
| ARCHITECTURE-012 | Task 5 | Phase 4 |
| TECHNOLOGY-001 | Tasks 0, 1 (Steps 3, 6) | — |
| TECHNOLOGY-002 | Tasks 1 (Step 3), 2 | Phase 2: move build logic to convention plugins (D4) |
| TECHNOLOGY-003 | Task 1 Step 1 | each upgrade |
| TECHNOLOGY-004 | Task 1 Steps 4–5 | — |
| TECHNOLOGY-005, -006, -014 | — | Phase 2 (Flyway's license goes through the Task 6 gate) |
| TECHNOLOGY-007 | — | Phase 3 |
| TECHNOLOGY-008 | Task 7 | Phase 4: stubs, deadlines, mTLS |
| TECHNOLOGY-009, -013 | — | Phase 7 |
| TECHNOLOGY-010 | Task 3; Task 8 for the CI artifact and diff | — |
| TECHNOLOGY-015 | Task 6 | Phase 7: release gate |
| USERS-001…005, IDENTITY-001…003, -005, -006 | Task 4 (IDENTITY-005 dependency direction) | Phases 2–3 |
| AUTHORIZATION-001 | — | Phase 6 |
| NOTIFICATIONS-001 | excluded by human decision | not yet analysed |

## Out of scope
Postgres/Flyway/Testcontainers (Phase 2), Keycloak/identity (Phase 3), gRPC stubs/server/client and HTTP contracts (Phase 4), events (Phase 5), images and ingress (Phase 7), anything in Notifications.
