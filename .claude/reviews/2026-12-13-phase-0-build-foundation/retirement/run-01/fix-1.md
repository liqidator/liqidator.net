## Remediation report, round 1 (implementation-fixer, verbatim summary)

| ID | Status | Fix |
|---|---|---|
| F1 | FIXED | ARCHITECTURE-011 Decision line now "Verify Modulith structure, Gradle project graph, prohibited BFF edges, protobuf compatibility and HTTP contracts on pull requests."; `**Amended:** 2026-12-14: licensing removed from the Decision; dependency license governance and SBOM generation are no longer project requirements.` added under Date (Date line got two trailing spaces for the line break); plan D5 row mentions the amendment, last column "the three ADRs' status lines; ARCHITECTURE-011 **Amended:** line". |
| F2 | FIXED | Task 1: ADRs line "(ARCHITECTURE-010 deprecated 2026-12-14, D5)"; Files and Produces lines "(removed 2026-12-14, D5)" after docs/licenses/approvals.md; Step 6 Stop bullet and Done-when "(retired 2026-12-14, D5)". Step 6 "Create approvals.md"/"Rows" bullets left under the existing retired note. |

Grep before: `10:... HTTP contracts and licensing on pull requests.`; after: only line 5 (Amended) mentions licensing.
Fixer build: `./backend/gradlew -p backend clean build --no-build-cache` BUILD SUCCESSFUL in 3s, 41 actionable tasks.
git diff --stat: 011-enforced-boundaries.md 5 +++--, plan 12 ++++++------ (2 files, 9 insertions, 8 deletions). TECHNOLOGY-001 and TECHNOLOGY-006 unchanged.
