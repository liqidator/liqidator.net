# PR #55 local review pilot release gate

The local review workflow is **verify-only**. It never obtains a GitHub App token and cannot publish a trusted check. A successful signature validation is evidence for the pilot, not merge authorization.

The local runner fetches a compare diff by immutable base/head SHA, sends its prompt through stdin, and includes security-critical modules from the immutable HEAD as review context. Claude Code runs with `--restricted`, `--disable-slash-commands`, `--strict-mcp-config` and `--tools ""`. The runner checks selected inherited environment variables and rejects root execution. **It does not inspect all customizations under HOME.** Restricted-mode behavior and OS isolation require independent verification; the reviewer account, credential scopes, network access and filesystem permissions remain unaudited.

**P0 publisher remains unresolved:** GitHub check-runs check-then-create is not atomic across publishers. Both local and API publisher entrypoints now fail closed and cannot POST or PATCH checks. The trusted merge precheck rejects v2 local attestations. This is a containment measure, **not an atomic publisher implementation**. Do not enable publisher workflows or trusted auto-merge until a shared single-writer/atomic reservation mechanism, immutable verdict enforcement, replay protection and full end-to-end verification exist.

The reviewer must be supplied the full trusted API workflow, local workflow, CI configuration and executed test evidence. A static diff-only review cannot establish that credentials are isolated from PR code or that CI actually runs the tests.

Keep PR #55 Draft and automatic squash merge disabled. Do not report this pilot as an approved security release until CI, negative tests, independent review and publisher E2E pass.
