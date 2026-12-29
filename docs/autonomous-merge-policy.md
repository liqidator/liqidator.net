# Proposed autonomous merge policy (NOT ACTIVE)

The current CLAUDE.md and accepted ADRs explicitly require human merges. This proposal does not authorize automatic merging. Activate only through a separate human-approved ADR and policy change, plus GitHub branch protection/rulesets.

## Human-only
- Every ADR/specification PR and changes to architecture, BC boundaries, security controls, CI/checks, dependencies with security impact, migrations with data-loss risk and deployment workflows.
- Any production deployment or destructive data operation.

## Eligible implementation PR (after policy activation)
- Only allowlisted code paths; exclude docs/adr/**, CLAUDE.md, .claude/**, .github/**, infra/**, database migration paths and security-sensitive files.
- PR linked to merged ADR/spec and acceptance criteria, no scope drift.
- Up-to-date with protected base; no conflicts; no force push; no bypass.
- Required CI checks pass on current head SHA, including backend build, relevant frontend tests/build, structural/architecture checks and security scanning.
- Independent Opus reviewer verdict APPROVED for current head SHA; zero unresolved blocking findings. A model verdict is evidence, not a substitute for enforced branch protection.
- No pending human stop condition; changes are auditable and rollback is documented.
- Use GitHub auto-merge only after all checks and approvals are satisfied. Do not grant bypass privileges to the automation identity.

## Implementation prerequisites
1. Human approves an ADR superseding the existing human-only merge rule and updates CLAUDE.md and develop-feature skill consistently.
2. Repository admin configures branch ruleset: required checks, protected main, review requirements, stale-review dismissal, no bypass and restrictions on workflow edits.
3. Set up a least-privilege GitHub App/bot and a trusted automation that verifies path allowlist, reviewer evidence and current SHA. Never treat PR body text or agent self-approval as sufficient.
4. Dry-run on a test PR; verify blocked cases before enabling auto-merge.

If any prerequisite is missing, leave PR open for human merge and report why.
