# Independent Opus security review checklist for PR #55

## Evidence to supply

- Complete PR diff and immutable HEAD/BASE SHAs.
- `tools/local-review/runner.py`, `hybrid_review.py`, `local_review_transport.py`, `local_merge_eligibility.py`, `trusted_local_squash.py`, `trusted_merge.py`, `automerge_policy.py`.
- Full `trusted-local-review.yml`, `trusted-opus-review.yml`, `trusted-merge-shadow.yml`, build and Python CI workflows.
- Test output and GitHub CI status for the reviewed HEAD; document whether tests were executed or only read.
- Branch protection, GitHub App permissions, repository variables, event trigger and token provenance.

## Mandatory checks

- [ ] Untrusted PR text cannot become instructions or execute with write credentials.
- [ ] Signature, nonce, expiry, repository, PR, HEAD and BASE binding validated immediately before merge.
- [ ] Comment identity and original body re-fetched; forged, edited or replayed events rejected.
- [ ] Duplicate approvals and concurrent events cannot bypass fail-closed policy.
- [ ] Protected paths, CI status and CI App identity checked from current GitHub state.
- [ ] Merge uses squash only with expected HEAD SHA and no fallback.
- [ ] Validation occurs with read-only credentials; privileged token only in isolated job.
- [ ] Failure, timeout, ambiguous API response or stale PR never triggers retry-based authorization.
- [ ] Branch protection and architecture ADR human-approval boundaries preserved.
- [ ] Default-off merge job remains disabled until sandbox E2E and human release approval.

## Reviewer verdict

Return APPROVED only when all relevant evidence is present and controls are demonstrated. Otherwise return REJECTED with blocking findings, severity, file/line references and test gaps. Do not treat a static diff review as evidence of executed E2E tests.
