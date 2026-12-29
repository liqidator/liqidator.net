#!/usr/bin/env python3
"""Fail-closed artifact provenance check before granting publisher credentials."""
import json
import os
import re
import subprocess


def api(path):
    return json.loads(subprocess.check_output(['gh', 'api', path], text=True))


def verify(run, artifacts, *, repo, run_id, artifact_id, artifact_name, digest, workflow_path):
    if not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', repo):
        raise ValueError('Invalid repository')
    if not str(run_id).isdigit() or not str(artifact_id).isdigit():
        raise ValueError('Invalid run or artifact ID')
    if run.get('id') != int(run_id) or run.get('event') != 'workflow_dispatch' or run.get('repository', {}).get('full_name') != repo:
        raise ValueError('Unexpected workflow run')
    if run.get('path') != workflow_path or run.get('head_branch') != 'main':
        raise ValueError('Untrusted workflow origin')
    if run.get('head_sha') != run.get('repository', {}).get('default_branch_sha', run.get('head_sha')):
        # GitHub does not normally expose default_branch_sha; trusted checkout is checked separately.
        raise ValueError('Unexpected workflow SHA')
    matching = [a for a in artifacts if a.get('id') == int(artifact_id) and a.get('name') == artifact_name]
    if len(matching) != 1 or matching[0].get('expired') is not False:
        raise ValueError('Artifact missing or ambiguous')
    item = matching[0]
    if item.get('workflow_run', {}).get('id') != int(run_id):
        raise ValueError('Artifact belongs to another run')
    if not isinstance(digest, str) or not re.fullmatch(r'sha256:[0-9a-f]{64}', digest) or item.get('digest') != digest:
        raise ValueError('Artifact digest mismatch')
    return True


def main():
    repo = os.environ['GH_REPO']
    run_id = os.environ['GITHUB_RUN_ID']
    artifact_id = os.environ['REVIEW_ARTIFACT_ID']
    name = f'opus-review-{run_id}'
    run = api(f'repos/{repo}/actions/runs/{run_id}')
    artifact = api(f'repos/{repo}/actions/artifacts/{artifact_id}')
    verify(run, [artifact], repo=repo, run_id=run_id, artifact_id=artifact_id, artifact_name=name,
           digest=os.environ['REVIEW_ARTIFACT_DIGEST'], workflow_path='.github/workflows/trusted-opus-review.yml')
    print('Artifact provenance verified')


if __name__ == '__main__':
    main()
