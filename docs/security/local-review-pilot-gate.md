# PR #55 local review pilot release gate

The local review workflow is **verify-only**. It never obtains a GitHub App token and cannot publish a trusted check. A successful signature validation is evidence for the pilot, not merge authorization.

The local runner now fetches a compare diff by immutable base/head SHA, passes its prompt through stdin, and includes security-critical modules from the immutable HEAD as review context. It rejects unexpected Claude customizations under the reviewer HOME. This check is defense-in-depth, **not** proof of isolation: the reviewer OS account, credential scopes, network access and filesystem permissions still require independent inspection.

**P0 publisher remains unresolved:** `publish_local_review.py` and the API publisher use check-then-create and support updating an existing check. Until there is a shared atomic reservation or equivalent single trusted publisher, replay protection and full end-to-end verification, do not activate publishing. Existing v2 attestation parsing is not a license to treat an arbitrary external_id as trusted; the trusted GitHub App and publisher provenance remain mandatory.

Keep PR #55 Draft and automatic squash merge disabled. Do not report this pilot as an approved security release until CI, negative tests and independent review pass.
