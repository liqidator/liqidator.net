"""Fail-closed single-writer publication core.

The storage adapter MUST provide an atomic, durable create-if-absent reservation
per (repository, PR, head SHA). No GitHub Check Runs list/create sequence is a
valid implementation. This module deliberately has no live GitHub adapter.
"""
import hashlib
import json
from dataclasses import dataclass


class PublicationConflict(RuntimeError):
    pass


@dataclass(frozen=True)
class Publication:
    repository: str
    pr: int
    head: str
    base: str
    verdict: str
    payload_digest: str
    transport_id: str

    @classmethod
    def from_record(cls, record, transport_id):
        from opus_review_publisher import RECORD_FIELDS
        from opus_reviewer import VERDICT_FIELDS, validate_verdict
        if not isinstance(record, dict) or set(record) != RECORD_FIELDS:
            raise ValueError('Invalid publication record')
        validate_verdict({k: record[k] for k in VERDICT_FIELDS})
        if record['verdict'] not in ('APPROVED', 'REJECTED'):
            raise ValueError('Unsupported verdict')
        if not isinstance(transport_id, str) or not transport_id:
            raise ValueError('Missing transport identity')
        if type(record['pullRequest']) is not int or record['pullRequest'] < 1:
            raise ValueError('Invalid PR number')
        digest = hashlib.sha256(json.dumps(record, sort_keys=True, separators=(',', ':'), ensure_ascii=False).encode()).hexdigest()
        return cls(record['repository'], record['pullRequest'], record['headSha'],
                   record['baseSha'], record['verdict'], digest, transport_id)

    @property
    def key(self):
        return (self.repository, self.pr, self.head)


class SingleWriter:
    """One-shot publisher; ambiguous outcomes are never retried automatically."""
    def __init__(self, ledger, sink):
        self.ledger = ledger
        self.sink = sink

    def publish(self, publication):
        # Atomic reservation precedes the only write. A failed sink leaves the
        # reservation in place, requiring human reconciliation, not retry.
        if not self.ledger.reserve_once(publication.key, publication):
            raise PublicationConflict('Replay or conflicting review for this PR head')
        self.sink.create_once(publication)
        return publication.payload_digest


class InMemoryReservationLedger:
    """Test-only adapter; NOT suitable for multiple processes or production."""
    def __init__(self):
        import threading
        self.lock = threading.Lock()
        self.reservations = {}

    def reserve_once(self, key, publication):
        with self.lock:
            if key in self.reservations:
                return False
            self.reservations[key] = publication
            return True
