# TECHNOLOGY-020: Spring Java Format for Java source formatting

**Status:** Accepted  
**Date:** 2026-12-16  
**Scope:** All Java sources (production and test) in the Gradle build  
**Supersedes:** none  

## Context
The backend has no automated Java formatting. Style depends on authors and reviewers, and formatting noise can hide real changes in reviews, including those of AI agents. A formatter adds a build-time tool and supply-chain surface, so it needs an ADR (`.claude/rules/engineering-decisions.md`).

## Decision
1. Use [Spring Java Format](https://github.com/spring-io/spring-javaformat) (Gradle plugin `io.spring.javaformat`) as the only Java formatter, with its defaults and no customization.
2. Apply the plugin centrally in the root `build.gradle.kts` to every subproject with Java sources, covering all source sets (main and test). The plugin resolves from the locked, verified build classpath like the other plugins (TECHNOLOGY-002); its version is pinned in `gradle/libs.versions.toml`.
3. Two separate capabilities, using the plugin's native tasks:
   - `format`: explicit, rewrites sources; never a dependency of `compileJava`, `build` or `check`.
   - `checkFormat`: read-only, fails on violations; wired into `check`, so the CI step `gradlew build` enforces it (ARCHITECTURE-011).
4. Agent and developer rules live in `.claude/rules/java-format.md`; formatter rules are not duplicated in instructions.
5. Formatting stays separate from architecture checks (`ArchitectureTest`, `verify*` tasks).
6. Checkstyle (Spring Java Format ships a Spring-conventions ruleset) is out of scope; it may be proposed in a later ADR.

## Alternatives
- **No formatter:** no new tool, but style drift and review noise.
- **Spotless (with google-java-format or Eclipse):** broader and widely used, but brings a second plugin and engine for a project on the Spring stack, and Google style differs from Spring's.
- **google-java-format alone:** opinionated and portable, but not the Spring convention and needs its own Gradle wiring.
- **IDE formatter settings only:** no enforcement in CI.

## Benefits
Consistent Spring-style code without style debates; smaller diffs; native `format`/`checkFormat` tasks need little build code; the Spring ecosystem and Boot BOM line already align with the project.

## Limitations
- Enforces layout only, not naming, imports policy or design; not a substitute for tests or `ArchitectureTest`.
- Defaults are not configurable by decision (tab indentation, 90-column wrapping); they differ from common Google-style habits.
- Compatibility with Java 25 syntax and with Lombok-annotated sources must be verified before adoption; if the plugin cannot parse the Java 25 sources, adoption stops and this ADR returns for review.
- Spring Java Format is maintained by the Spring team with a smaller community than Spotless.

## Consequences
- New build-time plugin with its transitive dependencies in the locks and `verification-metadata.xml`, updated per `docs/README.md`.
- Adoption needs a one-time reformat of existing Java sources. The expected scope must be reported first and the reformat committed separately from behavior changes.
- Contributors and agents run `format` before finishing a task; CI fails on unformatted code.

## Verification
- `./backend/gradlew -p backend checkFormat` passes on the formatted tree and does not modify sources.
- A deliberately misformatted file makes `checkFormat` and `check` fail; `format` corrects it.
- `check` depends on `checkFormat`; `compileJava` and `build` never run `format`.
- Dependency locks and verification metadata stay valid after adoption.

## Migration
After acceptance: add the plugin and catalog entry, relock, report the expected reformat scope, reformat in a separate commit, then enable `checkFormat` in `check`. Existing architecture and Lombok decisions are unchanged.
