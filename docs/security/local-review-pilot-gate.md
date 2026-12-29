# PR #55 local review pilot release gate

The local review workflow is intentionally **verify-only**. It does not create a GitHub App token or publish a trusted check. A successful signature validation is evidence for the pilot, not merge authorization.

Outstanding P0 findings: a single atomic/serialized trusted publisher shared by API and LOCAL, immutable replay handling, dependency integrity in privileged jobs, isolation audit, and an end-to-end check of the publisher. These must be resolved and independently reviewed before activating any privileged publisher. Keep automatic merge disabled.

The comment transport uses base64-encoded canonical JSON in a fenced block, so markdown backticks in review findings do not break parsing. The runner should supply large prompts through stdin and include relevant trusted publisher and validator sources in review context. Neither change removes the need for an independent security review.
