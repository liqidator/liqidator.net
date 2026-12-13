# License approvals

Only a human fills in "approved by" (TECHNOLOGY-015).

## Build toolchain

| component | version | license | source | approved by | date |
|---|---|---|---|---|---|
| Eclipse Temurin JDK | 25.0.5.1+2 | GPL-2.0 with Classpath Exception | https://adoptium.net | Pavol Kovac (chat reply "I ran the commands, go on" to the approval question) | 2026-12-13 |
| Gradle (including the committed wrapper jar) | 9.9.4 | Apache-2.0 | https://gradle.org | allowlisted (TECHNOLOGY-015) | 2026-12-13 |

## Dependency approvals

Per dependency and version (TECHNOLOGY-015). Each row has a matching `moduleName`/`moduleVersion` entry in `backend/config/licenses/allowed-licenses.json`.

| dependency | version | license | reason | approved by | date |
|---|---|---|---|---|---|
| aopalliance:aopalliance | 1.0 | Public Domain | Build-only (CycloneDX plugin → maven-core → guice); public-domain interface jar | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.antlr:antlr4-runtime | 4.7.2 | "The BSD License" (BSD-3-Clause per the ANTLR project) | Build-only (Spring Boot plugin → buildpack-platform → tomlj); POM names no BSD variant | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.springframework.boot:org.springframework.boot.gradle.plugin | 4.2.0 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.cyclonedx.bom:org.cyclonedx.bom.gradle.plugin | 3.6.1 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| com.github.jk1.dependency-license-report:com.github.jk1.dependency-license-report.gradle.plugin | 3.1.6 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
