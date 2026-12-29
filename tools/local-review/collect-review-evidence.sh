#!/bin/sh
# Read-only evidence collection. Run with GitHub CLI read access, NOT the signing key.
set -eu
repo=liqidator/liqidator.net
pr=55
out=${1:?Usage: collect-review-evidence.sh OUTPUT_DIRECTORY}
mkdir -p "$out"
gh pr view "$pr" --repo "$repo" --json number,headRefOid,baseRefOid,isDraft,state,mergeStateStatus > "$out/pr.json"
gh pr checks "$pr" --repo "$repo" > "$out/checks.txt" || true
gh pr diff "$pr" --repo "$repo" > "$out/diff.patch"
python3 -m unittest discover -s .github/scripts -p 'test_*.py' -v > "$out/python-scripts-tests.txt" 2>&1 || true
python3 -m unittest discover -s tools/local-review -p 'test_*.py' -v > "$out/local-runner-tests.txt" 2>&1 || true
printf '%s\n' 'Manually attach GitHub ruleset/branch-protection evidence, App installation permissions, check-run App identities and a statement of live E2E status.' > "$out/missing-external-evidence.txt"
echo 'Review evidence collected; inspect failures and fill missing external evidence before Opus review.'
