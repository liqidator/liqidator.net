#!/usr/bin/env python3
"""Prepare a bounded, read-only review request; does NOT claim an Opus verdict."""
import json
import os
import re
import subprocess
import sys


def main():
    repo = os.environ["GH_REPO"]
    number = str(os.environ["PR_NUMBER"])
    if not re.fullmatch(r"[\w.-]+/[\w.-]+", repo) or not number.isdigit():
        raise ValueError("Invalid repository or PR")
    pr = json.loads(subprocess.check_output(["gh", "api", f"repos/{repo}/pulls/{number}"], text=True))
    sha = pr.get("head", {}).get("sha", "")
    if pr.get("state") != "open" or pr.get("base", {}).get("ref") != "main" or not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise ValueError("PR not eligible for review preflight")
    print(json.dumps({"pr": int(number), "head_sha": sha, "review_status": "NOT_PERFORMED", "next": "Independent Opus execution via a trusted service, then trusted GitHub App check on this exact SHA"}))
    # No untrusted checkout, no model key, no write token, no approval.


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError) as exc:
        print(f"Preflight failed: {exc}", file=sys.stderr)
        sys.exit(1)
