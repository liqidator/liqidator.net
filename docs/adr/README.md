# Taking these ADRs to another project
The architecture and technology ADRs are written to be copied. The business ADRs are not: they describe this product.

## Copy
`architecture/` and `technology/`, without the deprecated ones (ARCHITECTURE-010, TECHNOLOGY-010, TECHNOLOGY-015).

Leave out what does not apply, and its entry in the index:

| ADR | Only for a product that |
|---|---|
| ARCHITECTURE-008, -012, -014; TECHNOLOGY-009, -017 | has a web app behind a BFF |
| TECHNOLOGY-007 | uses Keycloak |
| TECHNOLOGY-025 | sends email |
| TECHNOLOGY-026 | sends metrics to its own rules |
| TECHNOLOGY-027 | uses Keycloak and lets people register themselves |

## Adapt
1. `docs/adr/business/README.md`: the list of BCs (ARCHITECTURE-001).
2. References to `BUSINESS/...`, `USERS-...`, `IDENTITY-...` and `NOTIFICATIONS-...`: they are examples or reasons from this product. Replace them with your own, or remove them. `grep -rnE '(BUSINESS|USERS|IDENTITY|AUTHORIZATION|NOTIFICATIONS)[-/]' architecture technology` lists them. Class names such as `User` or `EmailSender` are examples too.
3. Dates and versions: check whether a version named in an ADR is still supported.
4. `productName` in `backend/gradle.properties` (ARCHITECTURE-004). Technical names are neutral and can stay.
5. The links to the repository in `infra/monitoring` (`runbook_url`).

## Bring the checks
Many "Verification" sections rely on code, not on people. Copy it as well, or change those sections to say that the check does not exist yet:

| Check | Where |
|---|---|
| `verifyProjectGraph`, `verifyPackageLayout`, `verifyLocksMatchCatalog`, `verifyLombokUsage`, `verifyProductName`, `verifyProtoContracts`, `verifyHttpContracts`, `verifyAlertRules` | `backend/build.gradle.kts` |
| `ArchitectureTest` of the core and of the BFF, `ContractConventionTest`, `ConfigurationMetadataTest` | `backend/apps/*/src/test` |
| Starters for idempotency, messages and outbox | `backend/shared/libs` |
| Workflow and secret scan | `.github/workflows`, `.gitleaks.toml` |
| Agent checklists that point to the ADRs | `CLAUDE.md`, `.claude/rules` |

Two settings live at GitHub and are not copied with the code: branch protection for `main` (ARCHITECTURE-011), and secret scanning with push protection (TECHNOLOGY-022).
