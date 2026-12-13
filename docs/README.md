# Documentation index
- [Architecture ADRs](adr/architecture/README.md)
- [Technology ADRs](adr/technology/README.md)
- [Business ADRs by bounded context](adr/business/README.md)
- [Open questions](open-questions.md)
- [Sources](sources.md)

ADRs own architecture responsibilities and rules. There is intentionally no separate responsibilities.md.

## Changing dependencies
Edit `backend/gradle/libs.versions.toml` or a build file, then in `backend/` run:

    ./gradlew --gradle-user-home "$(mktemp -d)" --no-daemon --write-verification-metadata sha256 resolveAndLockAll --write-locks updateLicenseInventory build licenseGate

The empty Gradle home matters: with a warm cache some checksums are missed and a clean machine fails. Review the diff of the lock files, `gradle/verification-metadata.xml` and `docs/licenses/inventory.csv` before committing.

## License gate
Run `./gradlew licenseGate` when changing dependencies and before a release; it is not part of `build` (a license finding never blocks local compilation, tests or `./gradlew build`). It fails when any dependency or build plugin lacks an allowed license (TECHNOLOGY-015 allowlist in `backend/config/licenses/allowed-licenses.json`), when `docs/licenses/inventory.csv` is out of date, or when a plugin-classpath module is missing from the report. The failing modules are listed in `backend/build/reports/dependency-license/dependencies-without-allowed-license.json`. Only a human approves an exception: a `moduleName`/`moduleVersion` entry in the allowlist file plus a row in `docs/licenses/approvals.md`. License names are mapped to SPDX ids only by `backend/config/licenses/license-normalizer-bundle.json`; map a name there only when it unambiguously names one license. Only licenses declared in a module's POM count (its own POM, else the nearest ancestor POM that declares any); jar manifests and bundled LICENSE/NOTICE files are ignored.

## SBOM
`./gradlew build` writes CycloneDX SBOMs (TECHNOLOGY-010): one per project in `<project>/build/reports/cyclonedx-direct/bom.{json,xml}` and the aggregate in `backend/build/reports/cyclonedx/bom.{json,xml}`. They cover every resolvable configuration, including tests.
