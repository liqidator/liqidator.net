"""Privileged squash merge entrypoint. Revalidates original signed event immediately before merge."""
import json
import os
import subprocess
from pathlib import Path
from local_merge_eligibility import evaluate


def main():
    if os.environ.get('TRUSTED_LOCAL_SQUASH_ENABLED') != 'true':
        raise RuntimeError('Trusted local squash merge is disabled')
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    result = evaluate(event, os.environ['LOCAL_REVIEW_PUBLIC_KEY'])
    # Revalidate original event and all external checks using read-only token
    # before switching to a narrowly scoped merge credential.
    repo, number, head = result['repository'], result['pr'], result['head']
    merge_token = os.environ.get('TRUSTED_MERGE_TOKEN', '')
    if not merge_token:
        raise RuntimeError('Merge credential missing')
    env = {**os.environ, 'GH_TOKEN': merge_token}
    # GitHub's PR merge API supports an expected head SHA and squash method.
    # No fallback to merge commits or rebase.
    payload = json.dumps({'merge_method': 'squash', 'sha': head})
    subprocess.run(['gh', 'api', '--method', 'PUT', f'repos/{repo}/pulls/{number}/merge',
                    '--input', '-'], input=payload, text=True, env=env,
                   capture_output=True, check=True)


if __name__ == '__main__':
    main()
