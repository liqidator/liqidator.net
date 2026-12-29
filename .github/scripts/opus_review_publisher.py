#!/usr/bin/env python3
"""Publish one check per PR head; fail closed on ambiguous existing checks."""
import json
import os
import re
import subprocess
from opus_reviewer import VERDICT_FIELDS, validate_verdict

SHA = re.compile(r"^[a-f0-9]{40}$")
CHECK_NAME = "trusted-opus-review"
RECORD_FIELDS = VERDICT_FIELDS | frozenset(("repository", "pullRequest", "headSha", "baseSha", "model"))


def gh(path):
    return json.loads(subprocess.check_output(["gh", "api", path], text=True))


def validate_record(record, repo, number):
    if not isinstance(record, dict) or set(record) != RECORD_FIELDS or not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repo) or not str(number).isdigit():
        raise ValueError("Invalid review record or identity")
    if record.get("repository") != repo or type(record.get("pullRequest")) is not int or record["pullRequest"] != int(number):
        raise ValueError("Review belongs to another PR")
    head, base = record.get("headSha"), record.get("baseSha")
    if not isinstance(head, str) or not SHA.fullmatch(head) or not isinstance(base, str) or not SHA.fullmatch(base):
        raise ValueError("Invalid SHA")
    validate_verdict({key: record[key] for key in VERDICT_FIELDS})
    if type(record.get("model")) is not str or not record["model"].startswith("claude-opus-"):
        raise ValueError("Unexpected model")
    pr = gh(f"repos/{repo}/pulls/{number}")
    if pr.get("head", {}).get("sha") != head or pr.get("base", {}).get("sha") != base or pr.get("state") != "open":
        raise ValueError("Review is stale")
    return head, base


def existing_checks(repo, head):
    items = []
    for page in range(1, 32):
        response = gh(f"repos/{repo}/commits/{head}/check-runs?per_page=100&page={page}")
        chunk = response.get("check_runs")
        if not isinstance(chunk, list):
            raise ValueError("Invalid check response")
        items.extend(c for c in chunk if c.get("name") == CHECK_NAME)
        if len(chunk) < 100:
            return items
    raise ValueError("Check pagination limit reached")


def choose_action(checks, expected_external_id, expected_app_id):
    if not isinstance(checks, list) or not str(expected_app_id).isdigit():
        raise ValueError("Invalid check configuration")
    if len(checks) > 1:
        raise ValueError("Ambiguous duplicate review checks: human intervention required")
    if not checks:
        return "create", None
    check = checks[0]
    if str(check.get("app", {}).get("id")) != str(expected_app_id):
        raise ValueError("Review check from unexpected GitHub App")
    if check.get("external_id") != expected_external_id:
        raise ValueError("Existing review for different run: human intervention required")
    if not isinstance(check.get("id"), int):
        raise ValueError("Invalid existing check ID")
    return "update", check["id"]


def publish(record, repo, number, run_id):
    if not str(run_id).isdigit():
        raise ValueError("Invalid run ID")
    head, base = validate_record(record, repo, number)
    external_id = f"opus-review:v1:{repo}:{number}:{head}:{base}:{run_id}"
    action, check_id = choose_action(existing_checks(repo, head), external_id, os.environ["TRUSTED_REVIEW_APP_ID"])
    validate_record(record, repo, number)
    success = record["verdict"] == "APPROVED" and not record["blockingFindings"]
    payload = {"name": CHECK_NAME, "head_sha": head, "status": "completed", "conclusion": "success" if success else "failure", "external_id": external_id, "output": {"title": "Independent Opus review", "summary": record["summary"][:60000]}}
    if action == "create":
        endpoint, method = f"repos/{repo}/check-runs", "POST"
    else:
        endpoint, method = f"repos/{repo}/check-runs/{check_id}", "PATCH"
    subprocess.run(["gh", "api", "--method", method, "-H", "Accept: application/vnd.github+json", endpoint, "--input", "-"], input=json.dumps(payload), text=True, check=True, capture_output=True)
    return success


if __name__ == "__main__":
    with open(os.environ["REVIEW_RESULT_FILE"], encoding="utf-8") as source:
        result = json.load(source)
    publish(result, os.environ["GH_REPO"], os.environ["PR_NUMBER"], os.environ["GITHUB_RUN_ID"])
