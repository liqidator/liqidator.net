# Engineering decisions and portability

Prefer standard, high-level, portable implementations when they satisfy the requirements.
Before making a decision with architectural impact, read the applicable ADRs and check for conflicts.
Use low-level APIs, vendor-specific SQL, or technology-specific optimizations only when a concrete need is demonstrated and the rationale, alternatives, trade-offs and verification approach are documented.
Do not silently introduce a new technology or contradict an accepted ADR. If no ADR covers a consequential choice, propose a decision for review before implementing it.
Treat ADRs as decisions, not as substitutes for tests or evidence.
