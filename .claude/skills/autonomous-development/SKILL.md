---
name: autonomous-development
description: Architecture-gated feature delivery with human ADR approval and independent Opus review
argument-hint: <feature request>
---
# Autonomous development

Binding: CLAUDE.md and accepted ADRs take precedence over this proposal.

1. DISCOVERY: Dispatch architecture-facilitator (Opus). Use Superpowers brainstorming, inspect relevant business, architecture and technology ADRs, clarify acceptance criteria, alternatives, security, contracts, data and rollback. Create an ADR/specification-only PR and STOP for human merge.
2. RESUME: Only after verifying that ADR PR was merged, start a new delivery run (manual invocation or separately configured trigger). Dispatch delivery-implementer (Sonnet) to plan, implement and verify on a feature branch using Superpowers and Ponytail.
3. REVIEW: Dispatch existing implementation-reviewer (Opus) independently with base SHA, approved ADRs, acceptance criteria, diff and test results. Remediate blocking findings and re-review at most twice. Stop on unresolved blockers.
4. PR: Open implementation PR with evidence. Follow docs/autonomous-merge-policy.md. The current human-only merge rule remains in force until separately approved and changed.
5. REPORT: Summarize delivered scope, ADR/implementation PR links, CI and tests, reviewer verdict, merge status, deviations, risks and unresolved items.

STOP AND ASK for new business/architecture decisions, ADR conflicts, BC creation/extraction, security or data-loss risks, destructive migrations, production deployment, unavailable/failing verification, unresolved critical findings or ambiguous merge eligibility. Do not silently weaken checks or invent approvals.
