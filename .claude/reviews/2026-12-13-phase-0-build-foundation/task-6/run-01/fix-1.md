## Summary
F1 is FIXED. The license gate now counts only the licenses declared in a module's own POM, or in its parent POM when the own POM declares none. Manifest and bundled-file licenses are ignored. The build now fails in checkLicense on three modules, as expected. I added no approvals, allowlist entries, exclusions or normalizer rules.

## Change
- Modified `backend/build.gradle.kts`.
  - Added `import com.github.jk1.license.ProjectData`.
  - Added a named class `DeclaredPomLicensesOnly : DependencyFilter`. It clears `manifests` and `licenseFiles` on every module in every configuration.
  - The filter is placed first in `filters`, before the existing `LicenseBundleNormalizer`.
  - Set `unionParentPomLicenses = false`.
- Changed `docs/licenses/inventory.csv` (58 lines), regenerated with `updateLicenseInventory`. The content changed because of the fix: manifest-derived project URLs and licenses are gone, and the license columns for jakarta.activation-api and cyclonedx-gradle-plugin changed (see the failing modules below).

## Reading of jk1 3.1.6
- The union of POM, manifest and license-file licenses is confirmed from the class model: `ModuleData` carries `manifests`, `licenseFiles` and `poms`.
- For `unionParentPomLicenses`, I did not read the source or confirm the flag's behavior in the jar. I took false to mean "parent licenses only when the module's own POM has none". That meaning comes from my recollection of the plugin's documentation, not from the jar.
- The behavior is consistent with the results. mysql-connector-j reports only the POM's GPL-2.0 with the Universal FOSS Exception. Before the fix it passed anyway.

## Task input key
The report task's input snapshot records filters only by `it.class.name`, and it also records `unionParentPomLicenses`. Changing the filter list and the flag changed the snapshot, so the task re-executed (3 executed, none up-to-date). The key does not track the filter's body. A later edit to the filter body that keeps the class name would not invalidate the task. That residual risk is known and was not addressed.

## Findings Resolution Matrix
| ID | Severity | Status | Root cause | Files | Verification |
|---|---|---|---|---|---|
| F1 | HIGH | FIXED | The gate accepted a module if any license from POM, manifest, bundled files or parent POM was allowed. | `backend/build.gradle.kts`, `docs/licenses/inventory.csv` | See the probe results below. |

## Regression probe
- Before the fix (RED): `testImplementation("com.mysql:mysql-connector-j:9.1.0")` in bc/users, run with `--write-locks --dependency-verification lenient checkLicense --no-build-cache`. It ended with BUILD SUCCESSFUL. It resolved to com.mysql:mysql-connector-j:26.10.0, whose only POM license is GPL v2 with Universal FOSS Exception.
- After the fix (GREEN): the same probe fails with `com.mysql:mysql-connector-j:26.10.0 - [The GNU General Public License, v2 with Universal FOSS Exception, v1.0]`.
- Plan Step 7a (`testImplementation`) and 7b (`compileOnly`) mariadb probes still fail. Both name `org.mariadb.jdbc:mariadb-java-client:3.5.11 - [LGPL-2.1-or-later]`.
- All probe edits were restored from backups taken before the probes, not via git. The backups are in `~/probebak` in WSL: `bc/users/build.gradle.kts`, `bc/users/gradle.lockfile` and `docs/licenses/inventory.csv`.

## Newly failing modules
These fail with `./backend/gradlew -p backend clean build --no-build-cache`, which stops at `:checkLicense` with BUILD FAILED. The task commit's own `checkLicense` run passed. Only these three modules fail.

| Module | Declared POM license | Brought in by |
|---|---|---|
| `org.cyclonedx:cyclonedx-gradle-plugin:3.6.1` | none | Root `buildscript` classpath (plugin). It is in `backend/buildscript-gradle.lockfile`. It previously passed only as Apache-2.0 from a bundled LICENSE file. |
| `jakarta.annotation:jakarta.annotation-api:3.0.0` | EPL 2.0 and GPL2 w/ CPE. Neither is on the allowlist. | `compileClasspath`, `runtimeClasspath`, `productionRuntimeClasspath`, `testCompileClasspath` and `testRuntimeClasspath` of `:apps:core-app` and `:apps:bff-app`. |
| `jakarta.activation:jakarta.activation-api:2.1.4` | EDL 1.0 (not allowlisted) | `testCompileClasspath` and `testRuntimeClasspath` of `:apps:core-app` and `:apps:bff-app`. |

The human needs to decide on these three modules: approve each one, normalize EDL 1.0 or EPL 2.0 to an allowed license, or drop the dependency.

## Architecture compliance
- Build logic stays in the root `build.gradle.kts` and is declarative in style. There are no new dependencies and no module or BC boundary changes.
- No ADR was touched. The allowlist is unchanged. The gate is stricter, which fits ARCHITECTURE-010 and TECHNOLOGY-015.

## Verification
- Build run: `./backend/gradlew -p backend clean build --no-build-cache`. It fails at `:checkLicense` on the three modules above. `verifyLicenseInventory` and the tests did not run because of the failure.
- Not run: `updateLicenseInventory` followed by a green build, which is impossible until the human resolves the three modules.
- `git status --short` shows:
  - ` M backend/build.gradle.kts`
  - ` M docs/licenses/inventory.csv`
  - `?? .claude/`
- Nothing was committed, stashed or pushed.

## Remaining issues
- The human decision on the three failing modules is needed.
- F2 to F5 are OUT_OF_SCOPE and untouched.

## Final status
PARTIALLY_FIXED. F1 is resolved and shown RED to GREEN. The build is red only because of the expected newly failing modules.
