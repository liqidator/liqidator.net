# Single-writer publisher: design and release gate

## Status

Core state machine and in-process E2E simulation implemented. **Production adapter is NOT implemented.** Both existing API and local publisher entrypoints remain disabled. No trusted check may be published through this core until the production adapter, CI, and live sandbox tests pass.

## Invariants

1. Reservation identity is `(repository, PR number, head SHA)`, shared by API and local review paths. The record also binds base SHA, verdict, payload digest, and transport identity.
2. A durable, linearizable **create-if-absent** operation reserves the identity before any GitHub Check Runs POST. A read-then-create check is forbidden.
3. No PATCH. No automatic retry after a reservation or an ambiguous network response. Reconciliation requires human approval and an audit trail.
4. Any replay, changed nonce/comment, rerun, changed digest, or changed verdict for the same PR head is rejected. A new HEAD can have a new reservation.
5. Local transport must be revalidated cryptographically, including expiry, source comment, repository, PR, head/base SHA and trusted key, immediately before the privileged phase. A JSON artifact alone is never authorization.
6. One trusted publisher identity holds the write credential; untrusted PR code never receives it. Both API and local paths must use the same reservation service and publisher. GitHub Actions concurrency alone does not provide cross-workflow atomicity.
7. The check must carry an independently verifiable attestation and the merge gate must reject ambiguity, duplicates and unknown App identity. v2 remains disabled until the full release gate passes.

## Production adapter options

Use a dedicated service with a transactional database unique constraint on `(repository, PR, head)` and an immutable row containing the payload digest and transport identity. A single worker processes reserved records. A durable outbox plus reconciliation handles crashes. PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` is one candidate for atomic reservation; the exact schema, authentication, durability and deployment require design review. In-memory locks, GitHub check-run listing, and per-workflow concurrency groups are insufficient.

## E2E test plan

- Unit/contract: create once, replay, changed verdict, changed nonce, parallel callers, crash after reservation, different head.
- Service integration: two independent processes against one real transactional ledger; exactly one reservation; durable restart and crash recovery; no duplicate GitHub POST.
- GitHub sandbox: run API and local review simultaneously, simulate API reruns and force-push, verify one immutable check and no PATCH; validate GitHub App identity and credential scope.
- Security: malformed signature, expired envelope, forged artifact, stale base/head, unauthorized actor, unexpected App, duplicate check and network timeouts all fail closed.
- CI: run all Python tests and service integration tests on trusted main code before obtaining App credentials; collect results and independent Opus audit evidence.

The `test_single_writer_e2e.py` suite is an **in-process simulation** using a test-only memory ledger and sink. It does not prove distributed atomicity or GitHub E2E correctness.
