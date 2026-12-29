# PR #55 final independent Opus review checklist

## Scope

Review PR #55 only as a **disabled pilot**. Explicitly distinguish defects exploitable while disabled from deferred blockers for future automatic publishing/merging. Do not mark deferred P0s resolved.

## Immutable evidence

- [ ] Record current PR HEAD and BASE SHA and complete immutable diff.
- [ ] Inspect all review, signing, transport, eligibility and merge Python modules, including `verify_review_artifact.py`.
- [ ] Inspect all relevant GitHub Actions workflow YAML files, including API, local, shadow, Python CI, build and secrets.
- [ ] Inspect all relevant unit/integration tests, including `test_trusted_merge.py` and `tools/local-review/test_runner_isolation.py`.
- [ ] Verify both test suite outputs and check runs for the exact HEAD, including App identities.
- [ ] Inspect branch protection/rulesets and GitHub App installation permissions from GitHub settings; record unavailable evidence as such.
- [ ] Confirm whether a live isolated E2E pilot was actually performed; do not infer one from mocked tests.

## Security checks

- [ ] Local signer is human-protected and cannot be modified and automatically merged.
- [ ] Review execution isolation, trusted checkout, key access and CLI flags are verified or explicitly documented as limitations.
- [ ] Ed25519, expiry, HEAD/BASE, comment identity, historical review, conflict and transport limits are checked.
- [ ] No API publish job mints a checks:write token; local publisher and privileged merge remain disabled.
- [ ] No alternate workflow or App permission bypasses the disabled state.
- [ ] CI covers `.github/scripts` and `tools/local-review`, with dependencies installed.
- [ ] Protected paths cover workflow and build/secrets gate inputs.
- [ ] Known replay/deletion and concurrent publishing P0s are listed as deferred, never claimed fixed.

## Verdict

Return `REJECTED` for missing required evidence or any unaccepted P0/P1 finding in the disabled pilot scope. Return `APPROVED` only for the exact reviewed HEAD with the explicitly limited disabled-pilot scope. **An approval is not permission to enable autonomous merge.**
