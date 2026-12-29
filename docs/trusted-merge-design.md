# Trusted merge: shadow implementation

**NOT ACTIVE. NO MERGE PERMISSIONS.** The manual workflows run trusted code from `main` and become usable after this PR is merged. They do not merge.

## Review trust boundary
- `trusted-opus-review.yml` is a preflight only. It verifies PR identity and captures the exact head SHA. It does not call Opus or publish an approval.
- Independent Opus execution must be implemented by a trusted service/job reading PR content only as untrusted data, bounding input, never executing PR code, and protecting model secrets. It must validate the structured verdict and blocking findings.
- A trusted GitHub App with Checks write permission must publish `trusted-opus-review` for the reviewed head SHA only after checking the real review. Its `external_id` contract is `opus-review:v1:<repository>:<PR-number>:<head-SHA>:<base-SHA>:<nonempty-run-ID>`. The app must generate the fields itself, not accept them from the implementer.
- Configure numeric `TRUSTED_REVIEW_APP_ID` and `TRUSTED_CI_APP_ID` repository variables. A check from a different App, wrong SHA, duplicate name or stale PR/base is rejected.

## Evaluator
- Read-only `trusted_merge.py` uses GitHub API to fetch PR, paginated files and check runs; re-reads PR to detect races.
- Requires exact names `build`, `secrets`, and `trusted-opus-review`, matching SHA, configured App identity, completed/success, and unique check per name. Requires `mergeable_state=clean`.
- `CANDIDATE` means precheck only, not permission to merge. It does not yet prove GitHub Actions workflow identity beyond App ID, full branch rules, semantic risk or actual review contents. These must be enforced by the trusted publisher/final gate.
- Non-candidate returns a failing exit code in shadow mode, but never merges. This workflow is manual, not a globally required CI check.

## Activation prerequisites
1. Implement trusted Opus execution and publisher with immutable review record and verified `external_id` binding.
2. Validate CI workflow run identity, exact check source, branch rules and semantic risk in a separate final gate.
3. Test both positive and negative scenarios, especially race conditions, and implement squash-only executor with expected SHA.
4. Enable only after human approval; no bypass privileges.
