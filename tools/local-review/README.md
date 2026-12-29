# Local Opus review: disabled pilot

This is **not** an autonomous merge or trusted check publisher. The API `trusted-opus-review.yml` can produce a read-only review artifact, but its publish job has been removed. The local `trusted-local-review.yml` validates signed PR comments read-only. The privileged merge job is hard-disabled. Do not interpret an eligible result as merge authorization.

## Identity and credentials

- The `opus-reviewer` Linux account holds the Claude login and Ed25519 signing key (0600). It must not hold a GitHub App private key or a GitHub write token.
- The separate *submitter* identity invokes `tools/local-review/submit.py` and needs GitHub permission to POST issue comments. Do not share its write credentials with the signing process.
- The comment is untrusted transport. Validation checks signature, PR/HEAD/BASE, expiry, configured author (`TRUSTED_LOCAL_REVIEW_AUTHOR`) and GitHub's remotely fetched comment. No trusted Check Run is published.

## CRITICAL: trusted checkout bootstrap

Never execute `runner.py` from an unreviewed PR checkout with access to the signing key. It imports local Python modules before loading the key. A Git branch name alone is not proof that the code is trusted. Run only from a separately maintained, human-reviewed, pinned commit of trusted `main`, with a clean worktree and verified provenance. A reviewer built in PR #55 must first be manually audited and merged without using its own unreviewed code to authorize that merge. Do not treat an Opus signature produced by a PR checkout as a trusted approval.

If a private signing key has already been exposed to code from an unverified PR checkout, treat it as potentially compromised: replace the key and update the corresponding public-key variable before any future trusted use. Keep the old key untrusted.

## Operation after bootstrap

1. In a dedicated, clean, pinned trusted checkout, confirm `git rev-parse HEAD` matches the approved commit and `git status --porcelain` is empty. Verify the commit against an independently approved SHA, not against the current PR.
2. Set `TRUSTED_REVIEW_REPOSITORY` and `LOCAL_OPUS_MODEL_ID` in the signer environment. Do not set `GH_TOKEN` or `GITHUB_TOKEN` to a write-capable token.
3. Run the local runner with `--repo`, `--pr`, `--signing-key` and `--output`; it must not write into the repository. A generated envelope is only an audit artifact.
4. If transporting a signed envelope, use the separate submitter identity to run `submit.py --envelope ...`. Never transfer the private signing key.
5. Inspect both Python test suites and the actual GitHub CI evidence separately. Runner source context does not prove live CI, branch protection or App permissions.

The `--restricted`, `--tools ''` and other Claude CLI flags are defense in depth, not an OS security boundary. No automatic fallback to paid API is configured. See `docs/security/pr55-final-opus-review-checklist.md` and `docs/security/trusted-review-publisher-audit.md`.
