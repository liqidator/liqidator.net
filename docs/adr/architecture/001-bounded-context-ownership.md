# ARCHITECTURE-001: BC ownership and responsibility

**Status:** Accepted
**Date:** 2026-12-13
**Amended:** 2026-12-27: which BCs exist and what each owns moved to the business ADRs.

## Context
Domain boundaries must remain stable across implementation choices.

## Decision
Every business fact has exactly one owning bounded context (BC). The list of BCs and what each owns is in the index of the business ADRs (`docs/adr/business/README.md`).

## Rules and responsibilities
Each BC owns its model, application logic, persistence, migrations and events. Cross-BC repository/table access forbidden.

## Consequences
Requires explicit contracts and workflows.

## Verification
`verifyProjectGraph`, Spring Modulith's `verify()` and one database role per BC (TECHNOLOGY-014) enforce the borders. Whether a fact has the right owner is review.
