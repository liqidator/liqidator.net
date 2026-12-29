# PR #55 local review pilot release gate

The intended design has three logical parts: local restricted Opus runner, signed review verification, and GitHub Actions merge eligibility. No database, outbox, or custom Check Runs publisher is required.

The current `trusted-local-review.yml` is **read-only shadow mode**. It verifies the signed comment, PR identity and current HEAD/BASE, approval, protected paths, required CI checks and CI App identity. It does not receive merge credentials or merge any PR. A valid review is not itself authorization.

The runner uses immutable compare, stdin, `--restricted`, `--disable-slash-commands`, `--strict-mcp-config` and `--tools ""`. This does not establish OS isolation; the reviewer account, credential scopes and filesystem remain an audit concern.

Before activating squash merge, implement a separate privileged job that re-fetches and revalidates the **original signed comment**, its expiry, PR head/base, CI and protected paths immediately before obtaining write credentials. A downloaded JSON summary alone is not trusted. Require exact expected HEAD SHA in the GitHub merge request and handle duplicate/replayed comment events fail-closed. Validate GitHub workflow concurrency behavior and merge authorization with real sandbox E2E tests. Protected architecture changes require human approval.

Keep PR #55 Draft, all legacy publisher entrypoints disabled, and automatic merge off until tests and independent audit pass.
