# Trusted review publisher security audit (PR #55)

Status: **not approved for autonomous merge**. This checklist is a review plan, not evidence of a completed penetration test.

## Trust boundaries

1. Treat PR code, issue comments, diff text and transported JSON as untrusted. Never execute PR code in a privileged publisher job.
2. Validate Ed25519 signature over canonical full envelope, configured public key, expiration, nonce, repository, PR number, HEAD and base SHA before acquiring the GitHub App token.
3. Fetch the comment and PR directly from GitHub. Bind comment ID to PR and signed record; reject deleted/edited/stale transport.
4. Keep publisher App credentials exclusively in a trusted workflow from the default branch. Limit App permissions to checks write and necessary read scopes.
5. Fail closed on API errors, pagination limits, unexpected App IDs, ambiguous checks, or changed PR SHA. CANDIDATE must never mean merge authorization.

## Replay and concurrency audit

- Same comment and nonce: idempotent update only when the existing check belongs to the configured App and has exactly the expected external ID.
- Different comment or nonce for the same HEAD: reject and require human intervention.
- Two existing trusted checks: reject; never select a successful one arbitrarily.
- Verify the PR again immediately before writing and inspect all check runs after writing.
- **Open finding, P0:** `choose_action(existing_checks(...))` followed by POST is a check-then-act race. Two workers may both observe no check and both create one. GitHub Actions concurrency for one workflow does not serialize a separate API workflow. A post-write check detects ambiguity but cannot prevent duplicate creation. Use a single trusted serialization mechanism shared by both providers, or a durable atomic reservation keyed by repository/PR/HEAD before enabling automatic merge.
- **Open finding, P0:** an existing same-external-ID check may be updated by a replay. Establish immutable approval semantics or verify that the signed envelope is byte-for-byte identical before permitting update.

## Negative test matrix

- Forged/modified signature; wrong key; expired envelope; replayed nonce; modified/deleted comment.
- Wrong repository/PR, changed head/base, draft/closed PR, wrong App identity.
- Concurrent local/local and local/API publications, duplicated check runs, API errors and partial writes.
- Run real integration tests with controlled concurrent jobs; mocked unit tests alone do not establish atomicity.

## Release gate

Do not merge PR #55 as a completed security feature until all P0 findings are resolved, tests and CI pass, and a real isolated local Opus E2E pilot succeeds. Automatic squash merge remains disabled.
