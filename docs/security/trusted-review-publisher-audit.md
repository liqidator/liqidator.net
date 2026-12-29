# Trusted review security audit: disabled pilot (PR #55)

Status: **DISABLED PILOT ONLY**. No autonomous merge, no trusted check publisher, no claim of production-ready replay protection. This document is an audit plan, not evidence of a penetration test.

## Current containment

- The privileged local merge job is hard-disabled with `if: ${{ false }}` and requires an environment and default-off variable for any future activation.
- The API publish job has been removed from `trusted-opus-review.yml`; the local publisher is not active. No disabled publisher should mint a checks:write token.
- Signed local reviews can be transported as PR comments and checked read-only. The comment list is a snapshot, not an immutable ledger. A deleted or withheld REJECTED review cannot be reliably detected.
- A `candidate` or `eligible` result is not a merge authorization.

## Known deferred blockers for future activation

- **P0:** Check-then-act race when multiple publisher workers observe no existing check and both create one. Needs a single trusted serialization mechanism or durable atomic reservation before activation.
- **P0:** Replay may update an existing trusted check. Needs immutable verdict semantics before activation.
- **P0:** Deletion/withholding of signed REJECTED comments can bypass snapshot conflict checks. Needs durable trusted verdict evidence before activation.
- **P1:** Real isolated local Opus E2E, race/replay tests and GitHub App permission audit are not yet evidenced.

These findings are **not resolved** by disabling the components; they are out of scope for this disabled pilot and must remain explicit in subsequent PRs.

## Manual merge release gate for PR #55

A human may consider **manual squash merge of disabled pilot code only** after all conditions hold:

1. Fresh Opus static review of exact HEAD/BASE, with all required source and evidence, has no unaccepted P0/P1 findings *within the disabled pilot scope*.
2. Both Python test suites and required GitHub CI checks pass for the exact HEAD; check provenance and dependencies.
3. Human verifies the disabled publisher and merge paths, no other write-capable bypass, repository rulesets, and GitHub App permissions.
4. Human explicitly accepts that the three deferred P0 findings above remain unresolved and that **no automated merge or trusted publishing** is authorized.
5. Any new commit invalidates the evidence and requires rerun.

If any condition fails, **NO-GO**. This gate does not permit turning on a publisher or autonomous merge. Future activation requires a separate security review and live E2E pilot.
