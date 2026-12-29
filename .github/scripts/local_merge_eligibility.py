"""Read-only local-review merge eligibility; never authorizes a merge by itself."""
import json
import os
from pathlib import Path
from local_review_transport import validate_event, parse_comment, MARKER
from hybrid_review import verify_envelope
from automerge_policy import classify
from trusted_merge import gh, pages


def check_unique_review(repo, number, head, base, comment_id, nonce, public_key):
    """Fail closed on multiple authentic reviews for the same commit pair.

    Historical signatures are checked at issuance, not at the current time.
    This snapshot is NOT a durable replay ledger; auto-merge stays disabled.
    """
    author = os.environ.get('TRUSTED_LOCAL_REVIEW_AUTHOR', '')
    if not author:
        raise ValueError('Trusted review author not configured')
    comments = pages(f'repos/{repo}/issues/{number}/comments')
    matches = []
    for comment in comments:
        if comment.get('user', {}).get('login') != author:
            continue
        body = comment.get('body')
        if not isinstance(body, str) or not body.startswith(MARKER):
            continue
        try:
            envelope = parse_comment(body)
            # Preserve strict signature and structural verification, without
            # making a past signed review expire retroactively for this scan.
            record = verify_envelope(envelope, public_key, now=envelope['issuedAt'])
        except (ValueError, KeyError, TypeError) as exc:
            raise ValueError('Unverifiable trusted review comment') from exc
        if record.get('repository') != repo or record.get('pullRequest') != number:
            raise ValueError('Trusted review identity mismatch')
        if record.get('headSha') == head and record.get('baseSha') == base:
            matches.append((comment.get('id'), envelope.get('nonce')))
    if matches != [(comment_id, nonce)]:
        raise ValueError('Duplicate, replayed or conflicting signed review')


def evaluate(event, public_key):
    author = os.environ.get('TRUSTED_LOCAL_REVIEW_AUTHOR', '')
    if not author or event.get('comment', {}).get('user', {}).get('login') != author:
        raise ValueError('Untrusted review author')
    record, comment_id, nonce = validate_event(event, public_key)
    if record['verdict'] != 'APPROVED' or record['blockingFindings']:
        raise ValueError('Opus did not approve')
    repo, number, head, base = (record['repository'], record['pullRequest'], record['headSha'], record['baseSha'])
    check_unique_review(repo, number, head, base, comment_id, nonce, public_key)
    pr = gh(f'repos/{repo}/pulls/{number}')
    if (pr.get('state') != 'open' or pr.get('draft') is not False or
            pr.get('mergeable') is not True or pr.get('mergeable_state') != 'clean' or
            pr.get('head', {}).get('sha') != head or pr.get('base', {}).get('sha') != base or
            pr.get('base', {}).get('ref') != 'main'):
        raise ValueError('PR not mergeable or changed')
    filenames = [f[k] for f in pages(f'repos/{repo}/pulls/{number}/files')
                 for k in ('filename', 'previous_filename') if k in f]
    if classify(filenames)['classification'] != 'candidate':
        raise ValueError('Protected paths require human review')
    checks = pages(f'repos/{repo}/commits/{head}/check-runs', 'check_runs')
    for name in ('build', 'secrets'):
        matching = [c for c in checks if c.get('name') == name]
        if len(matching) != 1 or matching[0].get('head_sha') != head or matching[0].get('conclusion') != 'success' or matching[0].get('status') != 'completed':
            raise ValueError('Required CI check missing, failed or ambiguous')
        expected_app = os.environ.get('TRUSTED_CI_APP_ID', '')
        if not expected_app.isdigit() or str(matching[0].get('app', {}).get('id')) != expected_app:
            raise ValueError('Untrusted CI check identity')
    return {'eligible': True, 'repository': repo, 'pr': number, 'head': head,
            'base': base, 'commentId': comment_id, 'nonce': nonce}


def main():
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    print(json.dumps(evaluate(event, os.environ['LOCAL_REVIEW_PUBLIC_KEY'])))


if __name__ == '__main__':
    main()
