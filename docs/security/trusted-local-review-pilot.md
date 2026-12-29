# Trusted local Opus review: safe pilot

## Scope and safety gate

Use a disposable, non-architectural test PR containing only a harmless source or test change. PR #55 remains Draft and is **not** the merge target. Never enable the privileged merge job on production PRs during the pilot. The workflow currently has `if: ${{ false }}` and must remain disabled until independent approval.

## Phase A: read-only validation

1. On trusted main, run all Python tests and inspect the exact pinned workflow source. Confirm no PR checkout runs with write credentials.
2. Create a disposable test branch and PR targeting main. Ensure changed files are not classified as protected by `automerge_policy.py`.
3. Generate an Opus review bound to that PR's immutable head/base SHAs, then post the signed review comment through the approved transport.
4. Observe `trusted-local-review` validation. Record event ID, comment ID, HEAD/BASE SHA, workflow run, verdict, and check results. No merge should occur.
5. Repeat with a deliberately invalid signature, expired envelope, REJECTED verdict, altered HEAD, changed base, failing CI and protected file. All must fail closed.
6. Replay the same comment event and submit a second signed approval for the same HEAD. Do not authorize merge unless replay/ambiguity handling is explicitly proven.

## Phase B: privileged sandbox, only after security review

Use a separate disposable repository or tightly scoped test environment with a dedicated GitHub App installation and protected branch rules. Enable the merge job **only** there, after reviewing the workflow, GitHub App permissions and replay behavior. Verify exactly one squash merge, no fallback merge method, expected HEAD SHA, no write credential in the validator, and no merge for any negative scenario. Do not treat a simulation as a live GitHub E2E test.

## Exit criteria

- CI green and independent Opus review reports no blocking findings.
- Full workflow and validation sources reviewed, including branch protection and required checks.
- Replay, concurrency, event authenticity and stale SHA tests demonstrated on the sandbox.
- Human confirms the scope before enabling automatic merge in the primary repository.

If any condition fails, keep merge disabled and require human intervention.
