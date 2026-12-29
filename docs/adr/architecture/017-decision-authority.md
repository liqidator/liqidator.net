# ARCHITECTURE-017: Who decides, and how ADRs change

**Status:** Accepted
**Date:** 2026-12-27
**Amended:** 2026-12-29 — conditional autonomous implementation squash merges under ARCHITECTURE-018; effective only after human merge of the approving PR.
**Related:** ARCHITECTURE-003, -011, -018

## Context
Much of the code is written by AI agents. They must know which decisions are theirs, and the rules must hold for people as well. Until now these rules stood only in the instructions of one agent tool.

## Decision
Agents and developers decide freely within the accepted ADRs. Decisions that are hard to undo belong to a human.

## Rules and responsibilities
**Only a human:**
- creates a BC or approves extracting one (ARCHITECTURE-003);
- accepts, changes or withdraws an ADR. Merging the pull request that contains the change is the acceptance, so the pull request names every change of meaning;
- merges into `main`, **except** for low-risk implementation PRs eligible for trusted autonomous squash merge under ARCHITECTURE-018 after its safeguards are configured and verified;
- weakens or removes a check, a test, a module border or a security rule.

**Everyone else:**
- Reads the applicable ADRs before a decision with architectural impact, and does not reopen accepted ones without new facts.
- Proposes an ADR when no ADR covers a consequential choice, and does not introduce a new technology silently.
- Prefers standard, high-level and portable solutions. A low-level API, vendor-specific SQL or a special optimisation needs a demonstrated need, and a note of the reason, the alternatives, the trade-offs and how it is verified.
- Treats an ADR as a decision, not as evidence: what it claims still needs tests.

**What an ADR contains.** Status, date, context, decision, rules, alternatives, consequences and verification. It holds rules that last. Migration steps, "current state" and what is not built yet belong in the pull request or in `docs/implementation-gaps.md`. A changed ADR gets an "Amended" line with the date and what changed.

**Agent instructions** (`CLAUDE.md`, `.claude/rules`) are short checklists that point to ADRs. They contain no rule of their own; if they differ from an ADR, the ADR wins.

## Alternatives
- **Rules only in agent instructions:** people do not read them, another tool ignores them, and they cannot be taken to another project with the ADRs.
- **An approval for every change:** safe, but takes away the speed agents bring.

## Consequences
A rule is written in one place. Agents stop and ask at the listed points, which costs time there.

## Verification
Branch protection on `main` (ARCHITECTURE-011), and autonomous merge gates in ARCHITECTURE-018. The rest is review.
