# Agent entrypoint
Read docs/README.md and only the ADRs relevant to the work.
Architecture: docs/adr/architecture/README.md
Technology: docs/adr/technology/README.md
Business: docs/adr/business/README.md
Coding rules: `.claude/rules/` (read those for the code you touch). Lombok rules bind only once TECHNOLOGY-019 is Accepted.
Never decide or execute BC-to-microservice extraction: HUMAN ONLY. Ask when creating a BC or when extraction becomes relevant.
Never bypass BC internal interfaces or BFF routing rules. Run tests and document gaps.
BFF -> core calls go through approved integration contracts (gRPC/protobuf, `contracts/`); a Gradle dependency from BFF projects to BC projects is forbidden (ARCHITECTURE-006, `verifyProjectGraph`).

## Workflow
- Work feature by feature: use the `develop-feature` skill (`/develop-feature <description>`) for a complete feature.
- Rely on the existing verification: `./backend/gradlew -p backend build` (structural checks, buf, `ArchitectureTest`). Never weaken it.
- Escalate new architectural decisions and ADR changes to the human; do not reopen accepted ADRs.
- Humans alone create BCs, approve extraction and merge pull requests.
