#!/usr/bin/env python3
"""Fail-closed provenance validation for a same-run review artifact."""
import json
import os
import re
import subprocess

SHA = re.compile(r'^[0-9a-f]{40}$')


def api(path):
    return json.loads(subprocess.check_output(['gh', 'api', path], text=True))


def verify(run, artifacts, *, repo, run_id, artifact_id, artifact_name, digest, workflow_path, expected_sha):
    if not isinstance(repo, str) or not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repo):
        raise ValueError('Invalid repository')
    if not str(run_id).isdigit() or not str(artifact_id).isdigit():
        raise ValueError('Invalid run or artifact ID')
    if not isinstance(expected_sha, str) or not SHA.fullmatch(expected_sha):
        raise ValueError('Missing trusted workflow SHA')
    if not isinstance(run, dict) or run.get('id') != int(run_id) or run.get('event') != 'workflow_dispatch':
        raise ValueError('Unexpected workflow run')
    if run.get('repository', {}).get('full_name') != repo or run.get('path') != workflow_path:
        raise ValueError('Untrusted workflow identity')
    if run.get('head_branch') != 'main' or run.get('head_sha') != expected_sha:
        raise ValueError('Untrusted workflow ref or SHA')
    if not isinstance(artifacts, list):
        raise ValueError('Invalid artifact response')
    matches = [a for a in artifacts if isinstance(a, dict) and a.get('id') == int(artifact_id) and a.get('name') == artifact_name]
    if len(matches) != 1 or matches[0].get('expired') is not False:
        raise ValueError('Artifact missing, expired or ambiguous')
    item = matches[0]
    if item.get('workflow_run', {}).get('id') != int(run_id):
        raise ValueError('Artifact belongs to another run')
    if not isinstance(digest, str) or not re.fullmatch(r'sha256:[0-9a-f]{64}', digest) or item.get('digest') != digest:
        raise ValueError('Artifact digest mismatch')
    return True


def main():
    repo = os.environ['GH_REPO']
    run_id = os.environ['GITHUB_RUN_ID']
    artifact_id = os.environ['REVIEW_ARTIFACT_ID']
    run = api(f'repos/{repo}/actions/runs/{run_id}')
    artifact = api(f'repos/{repo}/actions/artifacts/{artifact_id}')
    verify(run, [artifact], repo=repo, run_id=run_id, artifact_id=artifact_id,
           artifact_name=f'opus-review-{run_id}', digest=os.environ['REVIEW_ARTIFACT_DIGEST'],
           workflow_path='.github/workflows/trusted-opus-review.yml',
           expected_sha=os.environ['EXPECTED_WORKFLOW_SHA'])
    print('Artifact provenance verified')


if __name__ == '__main__':
    main()
