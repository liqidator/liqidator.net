"""Verify a signed local review before invoking the existing trusted publisher."""
import json
import os
import sys
from hybrid_review import verify_envelope
from opus_review_publisher import publish


def main():
    with open(os.environ['LOCAL_REVIEW_ENVELOPE_FILE'], encoding='utf-8') as f:
        envelope = json.load(f)
    record = verify_envelope(envelope, os.environ['LOCAL_REVIEW_PUBLIC_KEY'])
    repo, number = os.environ['GH_REPO'], int(os.environ['PR_NUMBER'])
    if record['repository'] != repo or record['pullRequest'] != number:
        raise ValueError('Wrong PR')
    # GitHub Actions run ID is the publisher identity; existing check enforces uniqueness.
    publish(record, repo, number, os.environ['GITHUB_RUN_ID'])


if __name__ == '__main__':
    sys.exit(main())
