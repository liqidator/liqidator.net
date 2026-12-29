#!/usr/bin/env python3
"""Fail-closed eligibility classifier. This does not merge or grant approval."""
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


def main():
    repo = os.environ["GH_REPO"]
    number = os.environ["PR_NUMBER"]
    raw = subprocess.check_output(
        ["gh", "api", "--paginate", f"repos/{repo}/pulls/{number}/files", "--jq", ".[].filename"],
        text=True,
    )
    paths = [line.strip() for line in raw.splitlines() if line.strip()]
    if not paths:
        raise ValueError("No changed files returned; refusing eligibility")
    rejected = [p for p in paths if p.startswith(PROTECTED) or SENSITIVE.search(p)]
    print(json.dumps({"changed_files": len(paths), "protected": rejected}, indent=2))
    if rejected:
        print("HUMAN REVIEW REQUIRED: protected/sensitive files changed")
        return 1
    print("Path precheck passed; NOT an auto-merge authorization. Independent review and exact-SHA CI gate still required.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, subprocess.CalledProcessError, ValueError, KeyError) as exc:
        print(f"Fail closed: {exc}", file=sys.stderr)
        sys.exit(1)
