# Agent entrypoint
Read `docs/README.md` and only the ADRs relevant to the work. The rules are in the ADRs; this file and `.claude/rules/` only point to them, and an ADR wins if they differ (ARCHITECTURE-017).

- Architecture: `docs/adr/architecture/README.md`
- Technology: `docs/adr/technology/README.md`
- Business: `docs/adr/business/README.md`
- Checklists for the code you touch: `.claude/rules/`

## Never without a human (ARCHITECTURE-003, ARCHITECTURE-017)
Create or extract a BC, change the meaning of an ADR, merge, or weaken a check, test, border or security rule. Ask instead.

## Workflow
- Feature by feature, with the `develop-feature` skill (`/develop-feature <description>`).
- Verify with `./backend/gradlew -p backend build`; web app: `npm test -- --watch=false` and `npm run build` in `frontend/web`.
- Record what is decided but not built in `docs/implementation-gaps.md`.
