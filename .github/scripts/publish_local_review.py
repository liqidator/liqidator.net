"""Publish a previously verified local review with immutable transport identity."""
import json
import os
import re
from opus_review_publisher import validate_record, existing_checks, choose_action, CHECK_NAME
import subprocess


def publish_local(payload, repo, number, run_id, app_id):
    if type(payload) is not dict or set(payload) != {'review', 'commentId', 'nonce'}:
        raise ValueError('Invalid validated payload')
    record = payload['review']
    head, base = validate_record(record, repo, number)
    comment_id = payload['commentId']
    nonce = payload['nonce']
    if type(comment_id) is not int or comment_id < 1 or type(nonce) is not str or not re.fullmatch(r'[a-f0-9]{32}', nonce):
        raise ValueError('Invalid transport identity')
    if not str(run_id).isdigit():
        raise ValueError('Invalid workflow run')
    external_id = f'opus-review:v2:local:{repo}:{number}:{head}:{base}:{comment_id}:{nonce}'
    action, check_id = choose_action(existing_checks(repo, head), external_id, app_id)
    # Existing check on same head is either idempotent same transport or a hard failure.
    validate_record(record, repo, number)
    conclusion = 'success' if record['verdict'] == 'APPROVED' and not record['blockingFindings'] else 'failure'
    data = {'name': CHECK_NAME, 'head_sha': head, 'status': 'completed', 'conclusion': conclusion,
            'external_id': external_id, 'output': {'title': 'Signed local Opus review', 'summary': record['summary']}}
    endpoint = f'repos/{repo}/check-runs' if action == 'create' else f'repos/{repo}/check-runs/{check_id}'
    method = 'POST' if action == 'create' else 'PATCH'
    subprocess.run(['gh', 'api', '--method', method, endpoint, '--input', '-'], input=json.dumps(data), text=True, check=True, capture_output=True)


if __name__ == '__main__':
    with open(os.environ['LOCAL_REVIEW_RESULT_FILE'], encoding='utf-8') as source:
        payload = json.load(source)
    publish_local(payload, os.environ['GH_REPO'], int(os.environ['PR_NUMBER']), os.environ['GITHUB_RUN_ID'], os.environ['TRUSTED_REVIEW_APP_ID'])
