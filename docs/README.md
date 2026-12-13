# Documentation index
- [Architecture ADRs](adr/architecture/README.md)
- [Technology ADRs](adr/technology/README.md)
- [Business ADRs by bounded context](adr/business/README.md)
- [Open questions](open-questions.md)
- [Sources](sources.md)

ADRs own architecture responsibilities and rules. There is intentionally no separate responsibilities.md.

## Changing dependencies
Edit `backend/gradle/libs.versions.toml` or a build file, then in `backend/` run:

    ./gradlew --gradle-user-home "$(mktemp -d)" --no-daemon --write-verification-metadata sha256 resolveAndLockAll --write-locks build

The empty Gradle home matters: with a warm cache some checksums are missed and a clean machine fails. Review the diff of the lock files and `gradle/verification-metadata.xml` before committing.

## SBOM
`./gradlew build` writes CycloneDX SBOMs (TECHNOLOGY-010): one per project in `<project>/build/reports/cyclonedx-direct/bom.{json,xml}` and the aggregate in `backend/build/reports/cyclonedx/bom.{json,xml}`. They cover every resolvable configuration, including tests.
