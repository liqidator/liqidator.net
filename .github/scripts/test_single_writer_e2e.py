"""In-process end-to-end publisher contract tests; no live App token or GitHub calls."""
import concurrent.futures
import sys
import threading
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from single_writer_publisher import (Publication, SingleWriter,
                                     InMemoryReservationLedger, PublicationConflict)

HEAD, BASE = 'a' * 40, 'b' * 40
RECORD = {'repository': 'example/repo', 'pullRequest': 55, 'headSha': HEAD,
          'baseSha': BASE, 'model': 'claude-opus-test', 'verdict': 'APPROVED',
          'blockingFindings': [], 'warnings': [], 'summary': 'reviewed'}


class RecordingSink:
    def __init__(self, fail=False):
        self.writes = []
        self.lock = threading.Lock()
        self.fail = fail

    def create_once(self, publication):
        if self.fail:
            raise OSError('simulated publisher failure')
        with self.lock:
            self.writes.append(publication)


class PublisherE2ETests(unittest.TestCase):
    def setUp(self):
        self.ledger = InMemoryReservationLedger()
        self.sink = RecordingSink()
        self.publisher = SingleWriter(self.ledger, self.sink)
        self.publication = Publication.from_record(RECORD, 'api-run-123')

    def test_first_publish_creates_exactly_one_immutable_result(self):
        digest = self.publisher.publish(self.publication)
        self.assertEqual(digest, self.publication.payload_digest)
        self.assertEqual(self.sink.writes, [self.publication])

    def test_replay_is_rejected_without_second_write(self):
        self.publisher.publish(self.publication)
        with self.assertRaises(PublicationConflict):
            self.publisher.publish(self.publication)
        self.assertEqual(len(self.sink.writes), 1)

    def test_changed_verdict_same_head_cannot_overwrite(self):
        self.publisher.publish(self.publication)
        rejected = Publication.from_record({**RECORD, 'verdict': 'REJECTED',
                                            'blockingFindings': ['bug']}, 'api-run-124')
        with self.assertRaises(PublicationConflict):
            self.publisher.publish(rejected)
        self.assertEqual(self.sink.writes[0].verdict, 'APPROVED')

    def test_changed_transport_id_same_head_cannot_replay(self):
        self.publisher.publish(self.publication)
        with self.assertRaises(PublicationConflict):
            self.publisher.publish(Publication.from_record(RECORD, 'new-comment'))

    def test_parallel_writers_share_single_atomic_reservation(self):
        start = threading.Event()
        def worker(_):
            start.wait()
            try:
                self.publisher.publish(self.publication)
                return True
            except PublicationConflict:
                return False
        with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
            futures = [pool.submit(worker, i) for i in range(32)]
            start.set()
            outcomes = [f.result() for f in futures]
        self.assertEqual(sum(outcomes), 1)
        self.assertEqual(len(self.sink.writes), 1)

    def test_sink_failure_does_not_release_reservation(self):
        publisher = SingleWriter(self.ledger, RecordingSink(fail=True))
        with self.assertRaises(OSError):
            publisher.publish(self.publication)
        with self.assertRaises(PublicationConflict):
            self.publisher.publish(self.publication)
        self.assertEqual(self.sink.writes, [])

    def test_different_head_is_separate_reservation(self):
        self.publisher.publish(self.publication)
        changed = Publication.from_record({**RECORD, 'headSha': 'c' * 40}, 'api-run-125')
        self.publisher.publish(changed)
        self.assertEqual(len(self.sink.writes), 2)


if __name__ == '__main__':
    unittest.main()
