"""Strictly parse and validate signed review from an issue_comment event."""
import base64
import json
import os
import re
import subprocess
from hybrid_review import verify_envelope

MARKER = '<!-- trusted-local-opus-review:v1 -->'


def parse_comment(body):
    if type(body) is not str or len(body.encode('utf-8')) > 25000:
        raise ValueError('Invalid comment size')
    match = re.fullmatch(re.escape(MARKER) + r'\n```base64\n([A-Za-z0-9+/=]+)\n```', body)
    if not match:
        raise ValueError('Invalid review comment format')
    try:
        raw = base64.b64decode(match.group(1), validate=True)
        if len(raw) > 18000:
            raise ValueError('Review envelope too large')
        return json.loads(raw)
    except (ValueError, UnicodeDecodeError):
        raise ValueError('Invalid review envelope encoding') from None


def gh(path):
    return json.loads(subprocess.check_output(['gh', 'api', path], text=True))


def validate_event(event, public_key):
    if event.get('action') != 'created' or 'pull_request' not in event.get('issue', {}):
        raise ValueError('Not a PR comment')
    repo = event['repository']['full_name']
    number = event['issue']['number']
    comment = event['comment']
    if type(comment.get('id')) is not int or comment['id'] < 1:
        raise ValueError('Invalid comment identity')
    envelope = parse_comment(comment['body'])
    record = verify_envelope(envelope, public_key)
    if record['repository'] != repo or record['pullRequest'] != number:
        raise ValueError('Review belongs to another PR')
    remote = gh(f"repos/{repo}/issues/comments/{comment['id']}")
    if remote.get('body') != comment['body'] or remote.get('id') != comment['id']:
        raise ValueError('Transport changed')
    pr = gh(f'repos/{repo}/pulls/{number}')
    if pr.get('state') != 'open' or pr.get('base', {}).get('ref') != 'main' or pr.get('head', {}).get('sha') != record['headSha'] or pr.get('base', {}).get('sha') != record['baseSha']:
        raise ValueError('Review stale')
    return record, comment['id'], envelope['nonce']


def main():
    with open(os.environ['GITHUB_EVENT_PATH'], encoding='utf-8') as source:
        event = json.load(source)
    record, comment_id, nonce = validate_event(event, os.environ['LOCAL_REVIEW_PUBLIC_KEY'])
    with open(os.environ['LOCAL_REVIEW_RESULT_FILE'], 'w', encoding='utf-8') as target:
        json.dump({'review': record, 'commentId': comment_id, 'nonce': nonce}, target)


if __name__ == '__main__':
    main()
