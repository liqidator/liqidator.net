# Trusted merge: shadow implementation

**NOT ACTIVE. NO MERGE PERMISSIONS.** `trusted-merge-shadow.yml` and `trusted-opus-review.yml` are manual, read-only workflows running code from `main`. They are only usable after this PR is merged to `main`.

## Review trust boundary
- `trusted-opus-review.yml` is a preflight only. It verifies PR identity and captures the exact head SHA. It does **not** call Opus or publish an approval.
- The independent Opus execution must be implemented as a separate trusted service/job that reads PR content strictly as untrusted data, bounds input size, avoids running PR code, and uses a secret not accessible to PR jobs. It must validate a structured verdict and blocking findings.
- Only a trusted GitHub App with Checks write permission may publish `trusted-opus-review` for the exact reviewed head SHA. Configure `TRUSTED_REVIEW_APP_ID` to its numeric GitHub App ID. Never accept PR comments, labels, branch artifacts or an arbitrary JSON file as review authorization.
- If the model service, trusted App, review check or SHA binding is missing, the evaluator returns WAITING, not CANDIDATE.

## Evaluator
- `trusted_merge.py` uses GitHub API to read PR, paginated files and checks. It fails closed on errors, stale/missing checks, unconfirmed mergeability, protected paths, absent review App or duplicate trusted review checks.
- `CANDIDATE` means read-only precheck only. It does not verify all branch rules, human approvals or semantic risk, and **must never directly trigger merge**.
- Required check names are currently `build` and `secrets`; confirm them against the repository's ruleset before activation.

## Next steps
1. Implement trusted Opus execution and GitHub App check publishing; bind verdict to SHA and make review stale on push.
2. Validate independent source and CI results; enforce branch rules and human-only changes in a separate final gate.
3. Test positive/negative PRs and races. Only then implement a squash-only merge executor with expected HEAD SHA.
4. Keep these workflows read-only until the human explicitly approves activation.
