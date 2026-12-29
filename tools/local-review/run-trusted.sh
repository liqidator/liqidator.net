#!/bin/sh
# Bootstrap from a separately audited, pinned trusted checkout only.
# This script itself must be obtained from the same approved commit.
set -eu
: "${TRUSTED_RUNNER_SHA:?Set independently approved full commit SHA}"
case "$TRUSTED_RUNNER_SHA" in *[!0-9a-f]*|'') echo 'Invalid approved SHA' >&2; exit 1;; esac
[ "${#TRUSTED_RUNNER_SHA}" -eq 40 ] || { echo 'Approved SHA must be 40 hex chars' >&2; exit 1; }
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd -P)
cd "$root"
[ "$(git rev-parse HEAD)" = "$TRUSTED_RUNNER_SHA" ] || { echo 'Checkout is not approved commit' >&2; exit 1; }
[ -z "$(git status --porcelain --untracked-files=all)" ] || { echo 'Checkout is dirty' >&2; exit 1; }
[ "$(git symbolic-ref --quiet --short HEAD 2>/dev/null || true)" != 'feature/hybrid-trusted-opus-review' ] || { echo 'Refusing PR feature branch' >&2; exit 1; }
exec python3 tools/local-review/runner.py "$@"
