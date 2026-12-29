#!/usr/bin/env python3
"""Read-only, fail-closed trusted merge precheck. CANDIDATE is never merge authorization."""
import json
import os
import re
import subprocess
import sys
from automerge_policy import classify

SHA = re.compile(r'^[a-f0-9]{40}$')
REQUIRED = ('build', 'secrets')
REVIEW_CHECK = 'trusted-opus-review'


def valid_check(check, name, sha, app_id):
    return (isinstance(check, dict) and check.get('name') == name and check.get('head_sha') == sha and
            str(check.get('app', {}).get('id')) == str(app_id) and check.get('status') == 'completed' and check.get('conclusion') == 'success')


def valid_attestation(external_id, repo, number, head, base):
    if not isinstance(external_id, str):
        return False
    v1 = f'opus-review:v1:{repo}:{number}:{head}:{base}:'
    if external_id.startswith(v1):
        return bool(re.fullmatch(r'(?:run-)?[1-9][0-9]*', external_id[len(v1):]))
    v2 = f'opus-review:v2:local:{repo}:{number}:{head}:{base}:'
    if external_id.startswith(v2):
        return bool(re.fullmatch(r'[1-9][0-9]*:[a-f0-9]{32}', external_id[len(v2):]))
    return False


def decide(pr, files, checks, *, ci_app_id=None, trusted_app_id=None, repository=None):
    if not isinstance(pr, dict) or pr.get('state') != 'open' or pr.get('draft') is not False:
        return 'HUMAN_REQUIRED', 'not_open_or_draft'
    if pr.get('base', {}).get('ref') != 'main':
        return 'HUMAN_REQUIRED', 'wrong_base'
    head, base, number = pr.get('head', {}).get('sha', ''), pr.get('base', {}).get('sha', ''), pr.get('number')
    if not isinstance(head, str) or not SHA.fullmatch(head) or not isinstance(base, str) or not SHA.fullmatch(base):
        return 'BLOCKED', 'invalid_commit_sha'
    if pr.get('mergeable') is not True or pr.get('mergeable_state') != 'clean':
        return 'WAITING', 'mergeability_not_clean'
    if not isinstance(files, list) or classify(files)['classification'] != 'candidate':
        return 'HUMAN_REQUIRED', 'protected_or_invalid_files'
    if not ci_app_id or not str(ci_app_id).isdigit():
        return 'WAITING', 'ci_app_not_configured'
    if not trusted_app_id or not str(trusted_app_id).isdigit():
        return 'WAITING', 'review_app_not_configured'
    if not isinstance(checks, list):
        return 'BLOCKED', 'checks_unavailable'
    for name in REQUIRED:
        matches = [c for c in checks if isinstance(c, dict) and c.get('name') == name]
        if len(matches) != 1 or not valid_check(matches[0], name, head, ci_app_id):
            return 'WAITING', f'required_check_{name}_untrusted_or_ambiguous'
    reviews = [c for c in checks if isinstance(c, dict) and c.get('name') == REVIEW_CHECK]
    if len(reviews) != 1 or not valid_check(reviews[0], REVIEW_CHECK, head, trusted_app_id):
        return 'WAITING', 'review_untrusted_or_ambiguous'
    if not repository or not isinstance(number, int) or number < 1:
        return 'WAITING', 'review_identity_missing'
    if not valid_attestation(reviews[0].get('external_id'), repository, number, head, base):
        return 'WAITING', 'review_attestation_missing_or_stale'
    return 'CANDIDATE', 'precheck_only_not_merge_authorization'


def gh(path):
    return json.loads(subprocess.check_output(['gh', 'api', path], text=True))


def pages(path, key=None):
    items = []
    for page in range(1, 32):
        response = gh(f"{path}{'&' if '?' in path else '?'}per_page=100&page={page}")
        chunk = response[key] if key else response
        if not isinstance(chunk, list):
            raise ValueError('Invalid paginated response')
        items.extend(chunk)
        if len(chunk) < 100:
            return items
    raise ValueError('Pagination limit reached')


def evaluate(repo, number):
    if not isinstance(repo, str) or not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repo) or not str(number).isdigit() or int(number) < 1:
        return {'decision': 'BLOCKED', 'reason': 'invalid_input'}
    try:
        pr = gh(f'repos/{repo}/pulls/{number}')
        files = [x[key] for x in pages(f'repos/{repo}/pulls/{number}/files') for key in ('filename', 'previous_filename') if key in x]
        sha = pr.get('head', {}).get('sha', '')
        if not isinstance(sha, str) or not SHA.fullmatch(sha):
            return {'decision': 'BLOCKED', 'reason': 'invalid_head_sha'}
        checks = pages(f'repos/{repo}/commits/{sha}/check-runs', 'check_runs')
        current = gh(f'repos/{repo}/pulls/{number}')
        if (current.get('head', {}).get('sha') != sha or current.get('base', {}).get('sha') != pr.get('base', {}).get('sha') or current.get('state') != pr.get('state') or current.get('draft') != pr.get('draft')):
            return {'decision': 'WAITING', 'reason': 'pr_changed_during_evaluation'}
        decision, reason = decide(current, files, checks, ci_app_id=os.environ.get('TRUSTED_CI_APP_ID'), trusted_app_id=os.environ.get('TRUSTED_REVIEW_APP_ID'), repository=repo)
        return {'decision': decision, 'reason': reason, 'pr': int(number), 'head_sha': sha}
    except (OSError, subprocess.CalledProcessError, ValueError, KeyError, TypeError, json.JSONDecodeError) as exc:
        return {'decision': 'BLOCKED', 'reason': 'github_lookup_failed', 'detail': str(exc)[:200]}


def main():
    result = evaluate(os.environ.get('GH_REPO', ''), os.environ.get('PR_NUMBER', ''))
    print(json.dumps(result, indent=2))
    return 0 if result['decision'] == 'CANDIDATE' else 1


if __name__ == '__main__':
    sys.exit(main())
