# Agent entrypoint
Read `docs/README.md` and only the ADRs relevant to the work. The rules are in the ADRs; this file and `.claude/rules/` only point to them, and an ADR wins if they differ (ARCHITECTURE-017).

- Architecture: `docs/adr/architecture/README.md`
- Technology: `docs/adr/technology/README.md`
- Business: `docs/adr/business/README.md`
- Checklists for the code you touch: `.claude/rules/`

## Human decisions (ARCHITECTURE-003, ARCHITECTURE-017, ARCHITECTURE-018)
Create or extract a BC, accept/change an ADR, or weaken a check, test, border or security rule: ask a human. ADR and other protected changes require human merge. Low-risk implementation PRs may be autonomously squash-merged only through the verified gate in ARCHITECTURE-018; otherwise ask a human.

## Workflow
- For new architecture/requirements: `/autonomous-development <description>` with a human ADR merge gate.
- For implementation of already approved scope: `/develop-feature <description>`.
- Verify with `./backend/gradlew -p backend build`; web app: `npm test -- --watch=false` and `npm run build` in `frontend/web`.
- Record what is decided but not built in `docs/implementation-gaps.md`.
