#!/usr/bin/env python3
"""Validate review records; publishing is fail-closed pending atomic single-writer audit."""
import json
import re
import subprocess
from opus_reviewer import VERDICT_FIELDS, validate_verdict

SHA = re.compile(r'^[a-f0-9]{40}$')
CHECK_NAME = 'trusted-opus-review'
RECORD_FIELDS = VERDICT_FIELDS | frozenset(('repository', 'pullRequest', 'headSha', 'baseSha', 'model'))


def gh(path):
    return json.loads(subprocess.check_output(['gh', 'api', path], text=True))


def validate_record(record, repo, number):
    if not isinstance(record, dict) or set(record) != RECORD_FIELDS or not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repo) or not str(number).isdigit():
        raise ValueError('Invalid review record or identity')
    if record.get('repository') != repo or type(record.get('pullRequest')) is not int or record['pullRequest'] != int(number):
        raise ValueError('Review belongs to another PR')
    head, base = record.get('headSha'), record.get('baseSha')
    if not isinstance(head, str) or not SHA.fullmatch(head) or not isinstance(base, str) or not SHA.fullmatch(base):
        raise ValueError('Invalid SHA')
    validate_verdict({key: record[key] for key in VERDICT_FIELDS})
    if type(record.get('model')) is not str or not record['model'].startswith('claude-opus-'):
        raise ValueError('Unexpected model')
    pr = gh(f'repos/{repo}/pulls/{number}')
    if pr.get('head', {}).get('sha') != head or pr.get('base', {}).get('sha') != base or pr.get('state') != 'open':
        raise ValueError('Review is stale')
    return head, base


def existing_checks(repo, head):
    items = []
    for page in range(1, 32):
        response = gh(f'repos/{repo}/commits/{head}/check-runs?per_page=100&page={page}')
        chunk = response.get('check_runs')
        if not isinstance(chunk, list):
            raise ValueError('Invalid check response')
        items.extend(c for c in chunk if c.get('name') == CHECK_NAME)
        if len(chunk) < 100:
            return items
    raise ValueError('Check pagination limit reached')


def choose_action(checks, expected_external_id, expected_app_id):
    """Legacy interface retained for tests; never authorize check creation/update."""
    raise RuntimeError('Publisher disabled: check-then-create cannot guarantee atomicity')


def publish(record, repo, number, run_id):
    raise RuntimeError('API publisher disabled: atomicity and immutable verdict gate unmet')


if __name__ == '__main__':
    raise SystemExit('API publisher disabled pending security release gate')
