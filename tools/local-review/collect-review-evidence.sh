#!/bin/sh
# Read-only evidence collection. Run from the repository with GitHub CLI read access.
set -eu
pr=55
out=${1:?Usage: collect-review-evidence.sh OUTPUT_DIRECTORY}
mkdir -p "$out"
repo=$(gh repo view --json nameWithOwner --jq '.nameWithOwner')
[ -n "$repo" ] || { echo 'Cannot resolve repository identity' >&2; exit 1; }
# gh pr view does not expose baseRefOid. The REST pull request contains base.sha.
gh api "repos/$repo/pulls/$pr" --jq '{number: .number, headSha: .head.sha, baseSha: .base.sha, baseRef: .base.ref, state: .state, draft: .draft}' > "$out/pr.json"
gh pr checks "$pr" --repo "$repo" > "$out/checks.txt"
gh pr diff "$pr" --repo "$repo" > "$out/diff.patch"
python3 -m unittest discover -s .github/scripts -p 'test_*.py' -v > "$out/python-scripts-tests.txt" 2>&1
python3 -m unittest discover -s tools/local-review -p 'test_*.py' -v > "$out/local-runner-tests.txt" 2>&1
printf '%s\n' 'Manually attach GitHub ruleset/branch-protection evidence, App installation permissions, check-run App identities and a statement of live E2E status.' > "$out/missing-external-evidence.txt"
echo 'Checks and tests succeeded. External evidence still required before Opus approval.'
