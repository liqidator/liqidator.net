"""Shared strict review contract and Ed25519 signed local attestations."""
import base64
import json
import re
import time
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PublicKey
from opus_reviewer import VERDICT_FIELDS, validate_verdict

SHA = re.compile(r'^[a-f0-9]{40}$')
RECORD_FIELDS = VERDICT_FIELDS | {'repository', 'pullRequest', 'headSha', 'baseSha', 'model'}
ENVELOPE_FIELDS = {'schemaVersion', 'provider', 'review', 'issuedAt', 'expiresAt', 'nonce', 'signature'}
# Reserve space for envelope metadata and signature under the 18 KB transport cap.
MAX_SIGNABLE_RECORD_BYTES = 17000


def canonical(value):
    return json.dumps(value, sort_keys=True, separators=(',', ':'), ensure_ascii=False).encode('utf-8')


def validate_review(record):
    if type(record) is not dict or set(record) != RECORD_FIELDS:
        raise ValueError('Unexpected review record')
    if type(record['repository']) is not str or not re.fullmatch(r'[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+', record['repository']):
        raise ValueError('Invalid repository')
    if type(record['pullRequest']) is not int or record['pullRequest'] < 1:
        raise ValueError('Invalid PR')
    if any(type(record[key]) is not str or not SHA.fullmatch(record[key]) for key in ('headSha', 'baseSha')):
        raise ValueError('Invalid SHA')
    if type(record['model']) is not str or not record['model'].startswith('claude-opus-'):
        raise ValueError('Invalid model')
    validate_verdict({key: record[key] for key in VERDICT_FIELDS})
    if len(canonical(record)) > MAX_SIGNABLE_RECORD_BYTES:
        raise ValueError('Review too large for signed comment transport')
    return record


def verify_envelope(envelope, public_key_b64, now=None):
    if type(envelope) is not dict or set(envelope) != ENVELOPE_FIELDS or envelope['schemaVersion'] != 1 or envelope['provider'] != 'local':
        raise ValueError('Invalid envelope')
    validate_review(envelope['review'])
    issued, expires = envelope['issuedAt'], envelope['expiresAt']
    now = int(time.time()) if now is None else now
    if type(issued) is not int or type(expires) is not int or not issued <= now < expires or expires - issued > 600:
        raise ValueError('Expired or invalid review')
    if type(envelope['nonce']) is not str or not re.fullmatch(r'[a-f0-9]{32}', envelope['nonce']):
        raise ValueError('Invalid nonce')
    signed = {k: v for k, v in envelope.items() if k != 'signature'}
    try:
        key = base64.b64decode(public_key_b64, validate=True)
        signature = base64.b64decode(envelope['signature'], validate=True)
        Ed25519PublicKey.from_public_bytes(key).verify(signature, canonical(signed))
    except Exception as exc:
        raise ValueError('Untrusted signature') from exc
    return envelope['review']
