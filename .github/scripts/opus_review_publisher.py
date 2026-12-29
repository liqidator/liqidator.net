#!/usr/bin/env python3
"""Publish a check only after independent review and exact PR identity validation."""
import json
import os
import re
import subprocess

from opus_reviewer import validate_verdict

SHA = re.compile(r"^[a-f0-9]{40}$")


def validate_record(record, repo, number):
    if not isinstance(record, dict) or not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repo) or not str(number).isdigit():
        raise ValueError("Invalid identity")
    if record.get("repository") != repo or record.get("pullRequest") != int(number):
        raise ValueError("Review belongs to another PR")
    head, base = record.get("headSha"), record.get("baseSha")
    if not isinstance(head, str) or not SHA.fullmatch(head) or not isinstance(base, str) or not SHA.fullmatch(base):
        raise ValueError("Invalid SHA")
    validate_verdict(record)
    if not str(record.get("model", "")).startswith("claude-opus-"):
        raise ValueError("Unexpected model")
    pr = json.loads(subprocess.check_output(["gh", "api", f"repos/{repo}/pulls/{number}"], text=True))
    if pr.get("head", {}).get("sha") != head or pr.get("base", {}).get("sha") != base or pr.get("state") != "open":
        raise ValueError("Review is stale")
    return head, base


def publish(record, repo, number, run_id):
    if not str(run_id).isdigit():
        raise ValueError("Invalid run ID")
    head, base = validate_record(record, repo, number)
    success = record["verdict"] == "APPROVED" and not record["blockingFindings"]
    payload = {"name": "trusted-opus-review", "head_sha": head, "status": "completed", "conclusion": "success" if success else "failure", "external_id": f"opus-review:v1:{repo}:{number}:{head}:{base}:{run_id}", "output": {"title": "Independent Opus review", "summary": record["summary"][:60000]}}
    subprocess.run(["gh", "api", "--method", "POST", "-H", "Accept: application/vnd.github+json", f"repos/{repo}/check-runs", "--input", "-"], input=json.dumps(payload), text=True, check=True, capture_output=True)
    return success


if __name__ == "__main__":
    with open(os.environ["REVIEW_RESULT_FILE"], encoding="utf-8") as source:
        result = json.load(source)
    publish(result, os.environ["GH_REPO"], os.environ["PR_NUMBER"], os.environ["GITHUB_RUN_ID"])
