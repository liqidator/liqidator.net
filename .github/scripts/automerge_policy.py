#!/usr/bin/env python3
"""Read-only PR path classification. Never authorizes a merge."""
import json
import os
import re
import subprocess
import sys

PROTECTED = (
    'docs/adr/', '.claude/', '.github/', 'infra/', 'CLAUDE.md',
    'tools/local-review/', '.gitleaks.toml',
    'backend/gradlew', 'backend/gradlew.bat', 'backend/gradle/',
    'backend/build.gradle', 'backend/build.gradle.kts',
    'backend/settings.gradle', 'backend/settings.gradle.kts',
    'backend/gradle.properties', 'backend/apps/Dockerfile',
    'docs/autonomous-development-policy.md', 'docs/autonomous-branch-rules.md',
)
SENSITIVE = re.compile(
    r'(auth(?:entication|orization|orize|n|z)?|access[-_]?control|permissions?|'
    r'security|secrets?|credentials?|tokens?|passwords?|crypt(?:o|ography)|'
    r'keys?|certificates?|migrations?|deploy(?:ment)?|billing|payments?|'
    r'iam|oauth|oidc|jwt|saml|keycloak|flyway)', re.I
)


def classify(paths):
    """Return human_required or candidate; candidate is never a merge authorization."""
    if not paths or any(not isinstance(p, str) or not p.strip() or p.startswith('/') or '..' in p.split('/') for p in paths):
        return {'classification': 'human_required', 'reason': 'missing_or_invalid_files', 'protected': []}
    rejected = [p for p in paths if p.startswith(PROTECTED) or SENSITIVE.search(p)]
    return {
        'classification': 'human_required' if rejected else 'candidate',
        'reason': 'protected_paths' if rejected else 'path_precheck_only',
        'protected': rejected,
    }


def main():
    try:
        repo = os.environ['GH_REPO']
        number = os.environ['PR_NUMBER']
        raw = subprocess.check_output(
            ['gh', 'api', '--paginate', f'repos/{repo}/pulls/{number}/files', '--jq', '.[].filename'],
            text=True,
        )
        result = classify(raw.splitlines())
    except (OSError, subprocess.CalledProcessError, KeyError) as exc:
        result = {'classification': 'human_required', 'reason': 'lookup_failed', 'protected': [], 'error': str(exc)}
    print(json.dumps(result, indent=2))
    output = os.environ.get('GITHUB_OUTPUT')
    if output:
        with open(output, 'a', encoding='utf-8') as stream:
            stream.write(f"classification={result['classification']}\n")
    return 0


if __name__ == '__main__':
    sys.exit(main())
