#!/usr/bin/env python3
"""Read-only PR path classification. Never authorizes a merge."""
import json
import os
import re
import subprocess
import sys

PROTECTED = (
    "docs/adr/", ".claude/", ".github/", "infra/", "CLAUDE.md",
    "docs/autonomous-development-policy.md", "docs/autonomous-branch-rules.md",
)
SENSITIVE = re.compile(r"(^|/)(auth|security|secrets?|migrations?|deploy|billing)(/|[-_.])", re.I)


def classify(paths):
    """Return human_required or candidate; candidate is never a merge authorization."""
    if not paths or any(not isinstance(p, str) or not p.strip() for p in paths):
        return {"classification": "human_required", "reason": "missing_or_invalid_files", "protected": []}
    rejected = [p for p in paths if p.startswith(PROTECTED) or SENSITIVE.search(p)]
    return {
        "classification": "human_required" if rejected else "candidate",
        "reason": "protected_paths" if rejected else "path_precheck_only",
        "protected": rejected,
    }


def main():
    try:
        repo = os.environ["GH_REPO"]
        number = os.environ["PR_NUMBER"]
        raw = subprocess.check_output(
            ["gh", "api", "--paginate", f"repos/{repo}/pulls/{number}/files", "--jq", ".[].filename"],
            text=True,
        )
        paths = raw.splitlines()
        result = classify(paths)
    except (OSError, subprocess.CalledProcessError, KeyError) as exc:
        result = {"classification": "human_required", "reason": "lookup_failed", "protected": [], "error": str(exc)}
    print(json.dumps(result, indent=2))
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as stream:
            stream.write(f"classification={result['classification']}\n")
    # A classified human-only PR is not a broken CI run. Eligibility is enforced by a separate trusted gate.
    return 0


if __name__ == "__main__":
    sys.exit(main())
