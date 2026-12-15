# Documentation index
- [Architecture ADRs](adr/architecture/README.md)
- [Technology ADRs](adr/technology/README.md)
- [Business ADRs by bounded context](adr/business/README.md)
- [Open questions](open-questions.md)
- [Sources](sources.md)

ADRs own architecture responsibilities and rules. There is intentionally no separate responsibilities.md.

## Development workflow
Features are built with the `develop-feature` skill (`.claude/skills/develop-feature/SKILL.md`): implement, verify, one independent review, pull request. Feature plans, when needed, are short and live in `superpowers/plans/`. Existing plans and review reports there and in `.claude/reviews/` are historical records.

## Changing dependencies
Edit `backend/gradle/libs.versions.toml` or a build file, then in `backend/` run:

    ./gradlew --gradle-user-home "$(mktemp -d)" --no-daemon --write-verification-metadata sha256 resolveAndLockAll --write-locks build

The empty Gradle home matters: with a warm cache some checksums are missed and a clean machine fails. Review the diff of the lock files and `gradle/verification-metadata.xml` before committing.


## Formatting Java
Spring Java Format (TECHNOLOGY-020). `format` rewrites sources and never runs as part of `build`; `checkFormat` is read-only, part of `check`, and enforced by CI through `build`.

    ./backend/gradlew -p backend format
    ./backend/gradlew -p backend checkFormat
