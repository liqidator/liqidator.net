## Remediation report, Task 6 round 2 (F7, F8, F9)

Status: F7 FIXED, F8 FIXED, F9 FIXED. Overall PARTIALLY_FIXED: the build is red by design. The human must decide on jakarta.xml.bind-api 4.0.5.

### F7 (HIGH): FIXED
- **Root cause:** jk1 3.1.6 `PomData` is one merged object per module, and the model does not keep parent POMs apart. So nearest-ancestor semantics cannot be built from the model. I re-read the POM chain.
- **Change (`backend/build.gradle.kts`):**
  - `DeclaredPomLicensesOnly` now takes `gradle.gradleUserHomeDir`.
  - It still clears manifests and license files.
  - For each module it reads the module's own `.pom` straight from `caches/modules-2/files-2.1/<g>/<a>/<v>`. If the own POM declares no licenses, it walks `<parent>` up to the nearest POM that declares any.
  - It then sets exactly those licenses on the module's `PomData`.
  - Results are cached per GAV. An unresolvable parent gives an empty list, so it fails closed.
- **Why the cache and not a Gradle resolution query:**
  - My first version used `createArtifactResolutionQuery`. It failed on POMs that are not in `verification-metadata.xml` (the jackson 2.22.x poms and the spring-boot plugin 4.2.0 pom).
  - Those failures were sticky. Every later query failed, and the filter silently did nothing.
  - jk1 itself reads the jar-embedded pom first, so it never needs those POMs.
  - Reading only files jk1 already fetched is safe. A POM absent from the cache leaves jk1's result untouched. That is a documented `shortcut:` comment in the code.
- **Comment fix:** the `unionParentPomLicenses = false` line now says jk1's union is off and `DeclaredPomLicensesOnly` applies the nearest-declaring-POM rule. The header comment explains jk1's merge behavior.
- **RED:** at the start of this session `checkLicense` was BUILD SUCCESSFUL. `licenses.csv` showed jakarta.xml.bind-api 4.0.5 as `GNU General Public License, version 2 with the GNU Classpath Exception`. This is the same stale-union result review-2 recorded. The filter was effectively not applied at that point. I could not re-create the pre-fix filter, because the old build file was not saved.
- **GREEN:** `./gradlew checkLicense --no-build-cache --rerun-tasks` fails with `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5 - [Eclipse Distribution License - v 1.0]`. That is the only failing module.
- **Outcome changes:** exactly one module, jakarta.xml.bind-api 4.0.5, which goes from pass to FAIL. I diffed the new `licenses.csv` against the inventory: one row differs, line 40. jackson-databind (2.22.3 and tools.jackson 3.1.8) and the other 160 modules are unchanged.
- **Not approved:** I added no approval, allowlist entry, exclusion or normalizer rule.
- **Inventory:** I regenerated `docs/licenses/inventory.csv` with `updateLicenseInventory`. Only line 40 changed, to EDL 1.0 with the edl-v10 URL. This resolves F2 for that row only; F2 is otherwise out of scope.

### F8 (MEDIUM): FIXED
- **Change:** `tasks.named("generateLicenseReport") { inputs.property("licensePolicyVersion", "3") }`. A one-line comment says to bump it when `DeclaredPomLicensesOnly` or the filters change, because Gradle fingerprints filters by class name only. I also replaced the misleading "class name is part of the input snapshot" comment.
- **Proof, with the build cache enabled:**
  - Two runs with the marker at "2" gave `generateLicenseReport UP-TO-DATE` both times.
  - After bumping to "3": `generateLicenseReport` was executed, not UP-TO-DATE.
  - A rerun without a change was UP-TO-DATE.
  - `clean` followed by a rerun re-executed, because there were no stored entries under "3".
- **Marker value:** I left it at "3" (it was "2" before the proof). The filter body changed during this round, so the marker is bumped.

### F9 (LOW): FIXED
I added one sentence to the "License gate" paragraph of `docs/README.md`. It says only licenses declared in a module's POM count (its own POM, else the nearest ancestor POM that declares any), and that jar manifests and bundled LICENSE/NOTICE files are ignored.

### Regression probes
I ran them in a throwaway copy (`~/rv7-probe`, since deleted) with `--write-locks --dependency-verification lenient checkLicense --no-build-cache`. Each fails with exactly the expected module:
- `testImplementation("com.mysql:mysql-connector-j:9.1.0")` in bc/users fails: `com.mysql:mysql-connector-j:26.10.0 - [The GNU General Public License, v2 with Universal FOSS Exception, v1.0]`.
- Plan Step 7a (mariadb as `testImplementation`) fails: `org.mariadb.jdbc:mariadb-java-client:3.5.11 - [LGPL-2.1-or-later]`.
- Plan Step 7b (mariadb as `compileOnly`) fails with the same message.
- `verification-metadata.xml` messages that appear in probe output are lenient-mode warnings, not the failure.

### Final build
- `./backend/gradlew -p backend clean build --no-build-cache` ended with BUILD FAILED at `:checkLicense`.
- The only failing module is `jakarta.xml.bind:jakarta.xml.bind-api:4.0.5 - [Eclipse Distribution License - v 1.0]`, as expected.
- 15 actionable tasks: 5 executed, 10 up-to-date.
- The tests, `verifyLicenseInventory` and `verifyPluginLicenseCoverage` did not run because of the failure. The inventory already matches the new report.

### Architecture compliance
- Build logic stays in the root `backend/build.gradle.kts`.
- There are no new dependencies and no module or BC boundary changes. No ADR or plan was touched.
- The gate is stricter, consistent with ARCHITECTURE-010 and TECHNOLOGY-015.

### Needs the human
Decide on jakarta.xml.bind-api 4.0.5. Its own POM declares nothing. Its parent `jakarta.xml.bind-api-parent` declares only EDL 1.0, which is not on the allowlist. Options are to approve it (allowlist entry plus an `approvals.md` row), approve and normalize EDL 1.0 (as was done for EPL 2.0), or drop the dependency. Until then the build stays red.

### Files changed
- `\\wsl.localhost\Ubuntu-24.04\home\liqidator\projects\liqidator.net\backend\build.gradle.kts`
- `\\wsl.localhost\Ubuntu-24.04\home\liqidator\projects\liqidator.net\docs\README.md`
- `\\wsl.localhost\Ubuntu-24.04\home\liqidator\projects\liqidator.net\docs\licenses\inventory.csv` (regenerated)

### Git state
`git status --short` shows the 5 task files plus `docs/README.md`, then `?? .claude/`. I committed, stashed and pushed nothing. No background processes are left (daemons stopped).

### Not checked, and one risk
- The filter relies on the Gradle cache file layout (`caches/modules-2/files-2.1`).
- If the cache lacks the own POM, it silently keeps jk1's merged result (the documented shortcut). The policy then could fail open for that module.
- That cannot happen when jk1 fetched the remote POM itself, which is the only case where ancestors get merged in.
- I did not test a `--offline` or fresh-cache scenario beyond the full build.
