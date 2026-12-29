"""Fail-closed squash-only merge. The workflow must revalidate before issuing a token."""
import json
import os
import subprocess
from pathlib import Path
from local_merge_eligibility import evaluate


def validate_current_event():
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    expected_repo = os.environ['GITHUB_REPOSITORY']
    if event.get('repository', {}).get('full_name') != expected_repo:
        raise ValueError('Event repository mismatch')
    return evaluate(event, os.environ['LOCAL_REVIEW_PUBLIC_KEY'])


def preflight():
    """Runs with read-only GITHUB_TOKEN, before App credentials are issued."""
    if os.environ.get('TRUSTED_LOCAL_SQUASH_ENABLED') != 'true':
        raise RuntimeError('Trusted local squash merge is disabled')
    result = validate_current_event()
    if not result['eligible']:
        raise ValueError('Not eligible')
    return result


def merge():
    """Revalidate using read-only token, then use App token only for squash PUT."""
    result = preflight()
    merge_token = os.environ.get('TRUSTED_MERGE_TOKEN', '')
    if not merge_token:
        raise RuntimeError('Merge credential missing')
    repo, number, head = result['repository'], result['pr'], result['head']
    payload = json.dumps({'merge_method': 'squash', 'sha': head})
    env = {**os.environ, 'GH_TOKEN': merge_token}
    completed = subprocess.run(
        ['gh', 'api', '--method', 'PUT', f'repos/{repo}/pulls/{number}/merge', '--input', '-'],
        input=payload, text=True, env=env, capture_output=True, check=True)
    response = json.loads(completed.stdout)
    if response.get('merged') is not True:
        raise ValueError('GitHub did not confirm merge')
    return response


def main():
    import sys
    if len(sys.argv) != 2 or sys.argv[1] not in ('preflight', 'merge'):
        raise SystemExit('Usage: trusted_local_squash.py preflight|merge')
    if sys.argv[1] == 'preflight':
        preflight()
    else:
        merge()


if __name__ == '__main__':
    main()
