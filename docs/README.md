# Documentation index
- [Architecture ADRs](adr/architecture/README.md)
- [Technology ADRs](adr/technology/README.md)
- [Business ADRs by bounded context](adr/business/README.md)
- [Taking the ADRs to another project](adr/README.md)
- [Explicit implementation gaps](implementation-gaps.md)
- [Operating the outbox](outbox-operations.md)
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

## Scanning for secrets
Gitleaks (TECHNOLOGY-022) scans the full history of every branch in CI with `.gitleaks.toml`; a stale branch with a finding fails every run until it is fixed or deleted. Before pushing, run the same scan from the repository root (in a git worktree, `.git` is only a file, so run it from the main checkout or use `dir` for the working tree):

    docker run --rm -v "$PWD:/repo" ghcr.io/gitleaks/gitleaks@sha256:c00b6bd0aeb3071cbcb79009cb16a60dd9e0a7c60e2be9ab65d25e6bc8abbb7f git /repo --config /repo/.gitleaks.toml --redact

A finding of a real secret means the secret is leaked: rotate it at its source first, then remove it.
