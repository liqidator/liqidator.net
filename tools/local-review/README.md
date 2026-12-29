# Hybrid local Opus review (pilot, fail closed)

The API workflow `.github/workflows/trusted-opus-review.yml` remains unchanged.

## Local mode

Use a dedicated WSL/Linux account with a separate HOME and Claude subscription login (`claude auth login`). Do not share the signing key, home directory, or write credentials with Sonnet. Run in a read-only isolated environment without repository write mounts, project hooks, MCP servers, or network egress beyond GitHub and Claude. The runner does not write to the repository.

Install Python `cryptography` in this trusted environment. Generate an Ed25519 PEM keypair using a trusted tool, store the private key with mode 0600 in the reviewer account only, and put the base64-encoded raw public key in GitHub variable `LOCAL_REVIEW_PUBLIC_KEY`. Never commit private keys.

Set `LOCAL_OPUS_MODEL_ID` to the exact model ID confirmed for the local Claude Code session. Run:

```bash
python3 tools/local-review/runner.py --pr 55 --signing-key /secure/reviewer-ed25519.pem --output /secure/review-55.json
```

Review output is an untrusted transport object until signature, PR identity, freshness, and GitHub App publisher checks pass. The local reviewer has no GitHub write token. Do not grant it the GitHub App private key. The publisher workflow must execute only trusted code from `main` and accept the envelope as data, never as code.

**Pilot limitation:** A secure transport/trigger for delivering signed envelopes into a trusted GitHub Actions run is not yet connected. Do not submit envelopes via PR files or untrusted workflow inputs and do not enable auto-merge. Until a trusted transport is implemented and end-to-end tested, signed local reviews are audit artifacts, not merge authorization.

## API mode

Existing manual `trusted-opus-review` GitHub Actions workflow remains available with `ANTHROPIC_API_KEY`, `OPUS_MODEL`, and the GitHub App secrets/variables. No automatic fallback to API is configured.
