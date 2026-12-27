# TECHNOLOGY-020: Spring Java Format for Java source formatting

**Status:** Accepted  
**Date:** 2026-12-16  
**Scope:** All Java sources (production and test) in the Gradle build  
**Supersedes:** none  
**Amended:** 2026-12-27: everyone runs `format` before finishing a task, until now only in the agent instructions; finished migration steps removed.  

## Context
Without automated formatting, style depends on authors and reviewers, and formatting noise can hide real changes in reviews, including those of AI agents. A formatter adds a build-time tool and supply-chain surface, so it needs an ADR (ARCHITECTURE-017).

## Decision
1. Use [Spring Java Format](https://github.com/spring-io/spring-javaformat) (Gradle plugin `io.spring.javaformat`) as the only Java formatter, with its defaults and no customization.
2. Apply the plugin centrally in the root `build.gradle.kts` to every subproject with Java sources, covering all source sets (main and test). The plugin resolves from the locked, verified build classpath like the other plugins (TECHNOLOGY-002); its version is pinned in `gradle/libs.versions.toml`.
3. Two separate capabilities, using the plugin's native tasks:
   - `format`: explicit, rewrites sources; never a dependency of `compileJava`, `build` or `check`.
   - `checkFormat`: read-only, fails on violations; wired into `check`, so the CI step `gradlew build` enforces it (ARCHITECTURE-011).
4. Everyone runs `format` on changed files before finishing a task. The formatter's output is never overridden by hand.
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
- It must be able to parse the project's Java version; check this before a Java upgrade.
- Spring Java Format is maintained by the Spring team with a smaller community than Spotless.

## Consequences
- New build-time plugin with its transitive dependencies in the locks and `verification-metadata.xml`, updated per `docs/README.md`.
- Adopting it in existing code needs one reformat, committed separately from behavior changes.
- Contributors and agents run `format` before finishing a task; CI fails on unformatted code.

## Verification
- `./backend/gradlew -p backend checkFormat` passes on the formatted tree and does not modify sources.
- A deliberately misformatted file makes `checkFormat` and `check` fail; `format` corrects it.
- `check` depends on `checkFormat`; `compileJava` and `build` never run `format`.
- Dependency locks and verification metadata stay valid after adoption.
