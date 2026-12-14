# License approvals

Only a human fills in "approved by" (TECHNOLOGY-015).

## Build toolchain

| component | version | license | source | approved by | date |
|---|---|---|---|---|---|
| Eclipse Temurin JDK | 25.0.5.1+2 | GPL-2.0 with Classpath Exception | https://adoptium.net | Pavol Kovac (chat reply "I ran the commands, go on" to the approval question) | 2026-12-13 |
| Gradle (including the committed wrapper jar) | 9.9.4 | Apache-2.0 | https://gradle.org | allowlisted (TECHNOLOGY-015) | 2026-12-13 |
| buf (Docker image bufbuild/buf@sha256:d81ef436d89faaffda2f5241ebccc9e4a5a9c3aed626a2dab1a54086b01487ed) | 1.76.0 | buf binary Apache-2.0; Alpine base image bundles GPL-2.0 tools (git, busybox), used at build time only, not distributed | https://github.com/bufbuild/buf | allowlisted (TECHNOLOGY-015) for buf; base image noted, not distributed | 2026-12-13 |
| GitHub Action actions/checkout (commit 3d3c42e5aac5ba805825da76410c181273ba90b1) | v7.0.1 | MIT | https://github.com/actions/checkout | allowlisted (TECHNOLOGY-015) | 2026-12-14 |
| GitHub Action actions/setup-java (commit d1374f8ac74474200d16ef8ecee22c7ae7a51880) | v6.3.0 | MIT | https://github.com/actions/setup-java | allowlisted (TECHNOLOGY-015) | 2026-12-14 |
| GitHub Action actions/upload-artifact (commit cf430e030ddbb5b0abf93d22962f4752f3646cd9) | v7.0.2 | MIT | https://github.com/actions/upload-artifact | allowlisted (TECHNOLOGY-015) | 2026-12-14 |

## Dependency approvals

Per dependency and version (TECHNOLOGY-015). Each row has a matching `moduleName`/`moduleVersion` entry in `backend/config/licenses/allowed-licenses.json`.

| dependency | version | license | reason | approved by | date |
|---|---|---|---|---|---|
| aopalliance:aopalliance | 1.0 | Public Domain | Build-only (CycloneDX plugin → maven-core → guice); public-domain interface jar | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.antlr:antlr4-runtime | 4.7.2 | "The BSD License" (BSD-3-Clause per the ANTLR project) | Build-only (Spring Boot plugin → buildpack-platform → tomlj); POM names no BSD variant | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.springframework.boot:org.springframework.boot.gradle.plugin | 4.2.0 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.cyclonedx.bom:org.cyclonedx.bom.gradle.plugin | 3.6.1 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| com.github.jk1.dependency-license-report:com.github.jk1.dependency-license-report.gradle.plugin | 3.1.6 | none declared (plugin marker) | Marker POM with no code; the plugin jar it points to is Apache-2.0 | Pavol Kovac (chat reply "approved" to the Task 6 approval question) | 2026-12-13 |
| org.cyclonedx:cyclonedx-gradle-plugin | 3.6.1 | none declared in POM (project publishes it as Apache-2.0) | Build-only plugin; the gate counts only POM-declared licenses | Pavol Kovac (chat reply "approve" to the Task 6 review question) | 2026-12-13 |
| jakarta.activation:jakarta.activation-api | 2.1.4 | EDL 1.0 (Eclipse Distribution License 1.0, BSD-3-Clause text) | Test classpath of both apps; EDL-1.0 is not on the allowlist | Pavol Kovac (chat reply "approve" to the Task 6 review question) | 2026-12-13 |
| jakarta.xml.bind:jakarta.xml.bind-api | 4.0.5 | EDL 1.0 (Eclipse Distribution License 1.0, from parent POM; own POM declares none) | Test classpath of both apps; EDL-1.0 is not on the allowlist | Pavol Kovac (chat reply "I approve" to the Task 6 review question) | 2026-12-13 |

Normalizer rule approved by Pavol Kovac (chat reply "approve", 2026-12-13): license name "EPL 2.0" maps to EPL-2.0 (needed for jakarta.annotation:jakarta.annotation-api 3.0.0, which declares "EPL 2.0" or "GPL2 w/ CPE").
