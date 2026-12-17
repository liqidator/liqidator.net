# TECHNOLOGY-022: Secret scanning with GitHub push protection and Gitleaks

**Status:** Accepted  
**Date:** 2026-12-17  
**Scope:** Every file and commit in the repository (backend, frontend, infra, docs) and the CI workflow  
**Supersedes:** none  
**Related:** TECHNOLOGY-021 (Sections 8 and 13, Migration step 7), ARCHITECTURE-011  

## Context
TECHNOLOGY-021 forbids committed secrets but leaves the check to review until a tool is chosen (Section 13). A one-time scan found none except clearly fake values (`.env.example`, `test-secret` and `users-test` in tests).

The repository is public. A secret is exposed the moment it is pushed, not when it is merged, and removing it from history does not undo that. Detection after the push still matters, because the secret must then be rotated. Prevention before the push matters more.

The secrets this project handles are mostly generic: database passwords, the Keycloak client secret, admin passwords. They are not provider tokens with a fixed format. Today GitHub secret scanning and push protection are both off for the repository. GitHub offers both at no cost for public repositories.

## Decision
1. **Prevention: GitHub secret scanning with push protection.** The repository owner enables both in the repository settings. Push protection rejects a push that contains a recognised provider token; scanning alerts on the existing history.
2. **Detection in CI: [Gitleaks](https://github.com/gitleaks/gitleaks)** (MIT), for generic secrets that GitHub's provider patterns do not cover.
   - CI MUST scan every commit of a pull request and every push to `main`, including commits whose secret a later commit removes. A finding fails the run.
   - It runs as the official container image pinned by digest, in the same way the build runs buf and Redocly. It is not run through a third-party GitHub Action.
   - It runs outside the Gradle build. Its history scan needs `.git`, which some local checkouts cannot provide (git worktrees, as with `verifyProtoBreaking`).
3. **Configuration:** one committed `.gitleaks.toml` that extends the default rules.
   - It allows only clearly fake values, by path and value: `.env.example` and test resources.
   - An inline `gitleaks:allow` is permitted only for a fake value, and the same line must say why.
   - Every addition to the allowlist is reviewed like code.
4. **Locally:** developers and agents SHOULD scan before pushing (`gitleaks git` on their commits, or `gitleaks dir`), with the same image and configuration. This is not enforced.
5. **On a finding:**
   - A false positive gets an allowlist entry under point 3.
   - A real secret is treated as leaked: rotate it at its source first, then remove it from the code. Rewriting history is not a fix and needs a human decision.

## Alternatives
- **GitHub secret scanning alone:** free and needs no CI code, but its patterns cover provider tokens. A generic password or client secret would pass. Kept as the first layer, not the only one.
- **Gitleaks alone:** finds generic secrets, but only after the push, which is too late in a public repository. Rejected as the only layer.
- **The `gitleaks-action` GitHub Action:** convenient, but it is third-party JavaScript that reads the repository in CI, and it needs a license key if the repository moves to an organisation. The pinned image does the same with fewer moving parts.
- **TruffleHog:** strong detection, and it can verify a candidate secret by calling the provider. Verification sends secrets to external services, and without it the tool is close to Gitleaks with a larger footprint (AGPL). Rejected.
- **A Gradle task in `check`:** would run with `build`, but a history scan cannot run in worktrees, and a working-tree-only scan misses secrets that were added and then removed. Rejected for now. It can be added later for the working tree if local enforcement becomes necessary.
- **A hand-written grep script:** the one-time scan in TECHNOLOGY-021 used one. Fine for a single review, but without maintained rules or entropy checks. Rejected.

## Benefits
- A provider token is stopped before it becomes public.
- Generic secrets are caught before they reach `main`, and the same configuration works locally.
- No new Gradle dependency, lockfile or verification metadata change.

## Limitations
- No tool reliably catches a low-entropy password in an arbitrary file. Review stays responsible (TECHNOLOGY-021 Section 13).
- Gitleaks runs after the push. In this repository a CI finding always means rotating the secret.
- Push protection depends on a repository setting that only the owner can change. CI cannot check that it is on.
- The image is pinned by digest, so updating it is a manual change, like the buf image.

## Consequences
- The CI workflow gets a second job. It needs the full history of the pull request, which the existing checkout already fetches (`fetch-depth: 0`).
- `.gitleaks.toml` becomes part of the repository's security configuration and is reviewed with it.
- The TECHNOLOGY-021 Section 13 row "No hardcoded secrets in the repository" is covered by this ADR. TECHNOLOGY-021 itself is unchanged.

## Verification
- A pull request that adds a fake but well-formed secret (for example a generic high-entropy `client-secret` value outside the allowlist) fails the Gitleaks job. A commit that adds it and a later commit that removes it still fail.
- The full history of `main` scans clean with the committed configuration, so the allowlist has no entry for a real secret.
- The repository settings show secret scanning and push protection as enabled.

## Migration
After acceptance:
1. The owner enables secret scanning and push protection, then reviews any alerts on the history.
2. A pull request adds `.gitleaks.toml` and the CI job, with the image pinned by digest. It reports the full-history scan result.
3. TECHNOLOGY-021 Migration step 7 is then done for secrets. Magic-number analysis is still open.
