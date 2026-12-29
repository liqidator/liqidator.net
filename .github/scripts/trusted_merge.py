#!/usr/bin/env python3
"""Fail-closed, read-only merge eligibility evaluator. NEVER performs a merge."""
import json
import os
import re
import subprocess
import sys

SHA = re.compile(r"^[a-f0-9]{40}$")
REQUIRED = ("build", "secrets")
REVIEW_CHECK = "trusted-opus-review"


def decide(pr, files, checks, *, trusted_app_id=None):
    """Return a deterministic decision; external inputs must be fetched from GitHub."""
    if not isinstance(pr, dict) or pr.get("state") != "open" or pr.get("draft") is not False:
        return "HUMAN_REQUIRED", "not_open_or_draft"
    if pr.get("base", {}).get("ref") != "main":
        return "HUMAN_REQUIRED", "wrong_base"
    head = pr.get("head", {}).get("sha", "")
    if not SHA.fullmatch(head):
        return "BLOCKED", "invalid_head_sha"
    if pr.get("mergeable") is not True or pr.get("mergeable_state") not in ("clean", "unstable"):
        return "WAITING", "mergeability_not_confirmed"
    if not files or not isinstance(files, list):
        return "HUMAN_REQUIRED", "missing_files"
    # Import the same conservative path policy, when present in trusted main.
    from automerge_policy import classify
    classification = classify(files)
    if classification["classification"] != "candidate":
        return "HUMAN_REQUIRED", classification["reason"]
    if not trusted_app_id or not str(trusted_app_id).isdigit():
        return "WAITING", "trusted_review_app_not_configured"
    if not isinstance(checks, list):
        return "WAITING", "checks_unavailable"
    for name in REQUIRED:
        matches = [c for c in checks if c.get("name") == name and c.get("head_sha") == head]
        if not matches or any(c.get("status") != "completed" or c.get("conclusion") != "success" for c in matches):
            return "WAITING", f"required_check_{name}_not_green"
    review = [c for c in checks if c.get("name") == REVIEW_CHECK and c.get("head_sha") == head and
              str(c.get("app", {}).get("id")) == str(trusted_app_id) and
              c.get("status") == "completed" and c.get("conclusion") == "success"]
    if len(review) != 1:
        return "WAITING", "trusted_review_missing_or_ambiguous"
    # A successful check is not a full merge authorization: semantic and ruleset validation remain external.
    return "CANDIDATE", "read_only_precheck_passed"


def gh(path):
    return json.loads(subprocess.check_output(["gh", "api", path], text=True))


def evaluate(repo, number):
    if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repo) or not str(number).isdigit() or int(number) < 1:
        return {"decision": "BLOCKED", "reason": "invalid_input"}
    try:
        pr = gh(f"repos/{repo}/pulls/{number}")
        files = []
        page = 1
        while True:
            chunk = gh(f"repos/{repo}/pulls/{number}/files?per_page=100&page={page}")
            if not isinstance(chunk, list):
                raise ValueError("Invalid files response")
            files.extend(x["filename"] for x in chunk)
            if len(chunk) < 100:
                break
            page += 1
            if page > 30:
                raise ValueError("Too many files")
        sha = pr.get("head", {}).get("sha", "")
        if not SHA.fullmatch(sha):
            return {"decision": "BLOCKED", "reason": "invalid_head_sha"}
        checks = []
        page = 1
        while True:
            response = gh(f"repos/{repo}/commits/{sha}/check-runs?per_page=100&page={page}")
            chunk = response["check_runs"]
            checks.extend(chunk)
            if len(chunk) < 100:
                break
            page += 1
            if page > 30:
                raise ValueError("Too many checks")
        decision, reason = decide(pr, files, checks, trusted_app_id=os.environ.get("TRUSTED_REVIEW_APP_ID"))
        return {"decision": decision, "reason": reason, "pr": int(number), "head_sha": sha}
    except (OSError, subprocess.CalledProcessError, ValueError, KeyError, TypeError, json.JSONDecodeError) as exc:
        return {"decision": "BLOCKED", "reason": "github_lookup_failed", "detail": str(exc)[:200]}


def main():
    result = evaluate(os.environ.get("GH_REPO", ""), os.environ.get("PR_NUMBER", ""))
    print(json.dumps(result, indent=2))
    # Shadow mode: never authorize or perform a merge, even on CANDIDATE.
    return 0


if __name__ == "__main__":
    sys.exit(main())
