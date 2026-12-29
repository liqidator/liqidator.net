# Trusted Opus Review setup

This workflow is manual (`workflow_dispatch`) and does not merge PRs. Its code is checked out from trusted `main`; PR diffs are read as untrusted data. The reviewer has no GitHub write token. The publisher obtains a short-lived GitHub App token with Checks write and PR read only. Never run code from the PR in this workflow.

## Required configuration

1. Create and install a dedicated GitHub App for this repository with Checks: read/write, Pull requests: read and Contents: read. Do not grant Contents write or Administration privileges.
2. Set Actions secrets `ANTHROPIC_API_KEY` and `REVIEW_APP_PRIVATE_KEY`.
3. Set Actions variables `REVIEW_APP_ID`, `TRUSTED_REVIEW_APP_ID` (same numeric GitHub App ID), and `OPUS_MODEL` (explicit supported `claude-opus-*` model identifier). Configure `TRUSTED_CI_APP_ID` for the existing evaluator separately.
4. Merge this PR before running the workflow, because it deliberately executes only trusted main code.
5. Actions > trusted-opus-review > Run workflow, input the PR number. Confirm `trusted-opus-review` check is from the configured App and bound to the current PR SHA.

The publisher intentionally fails closed on stale PRs, malformed responses, API errors and model failures. This workflow does not create an approval on review failure. It does not grant merge authorization: `trusted_merge.py` is still read-only.

## Remaining limitations

- A successful AI review is not a formal security proof. Human review is still required for sensitive paths and governance changes.
- The evaluator currently uses the review check's external_id as attestation; it does not independently retrieve an immutable review record. Do not enable autonomous merge until this gap is closed.
- For very large diffs, manual review is required. A model response may omit context; do not treat this as unconditional approval.
