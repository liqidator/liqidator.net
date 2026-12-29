"""Regression tests for attestation identity and publisher replay/concurrency boundaries."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).parent))
import trusted_merge as gate
import opus_review_publisher as publisher
import publish_local_review as local

REPO = 'owner/repo'
HEAD = 'a' * 40
BASE = 'b' * 40
PREFIX = f'opus-review:v2:local:{REPO}:55:{HEAD}:{BASE}:'
V1 = f'opus-review:v1:{REPO}:55:{HEAD}:{BASE}:'


class AttestationTests(unittest.TestCase):
    def test_v1_accepted_legacy_and_numeric(self):
        for suffix in ('123', 'run-123'):
            self.assertTrue(gate.valid_attestation(V1 + suffix, REPO, 55, HEAD, BASE))

    def test_v1_rejects_arbitrary_identifiers(self):
        for suffix in ('', 'run-', 'run-0', '0', 'run-01', 'abc', 'run-1-extra', '1:2', ' 123'):
            with self.subTest(suffix=suffix):
                self.assertFalse(gate.valid_attestation(V1 + suffix, REPO, 55, HEAD, BASE))

    def test_v2_strict_transport_identity(self):
        self.assertTrue(gate.valid_attestation(PREFIX + '123:' + 'f' * 32, REPO, 55, HEAD, BASE))
        for suffix in ('0:' + 'f' * 32, '01:' + 'f' * 32, '123:' + 'F' * 32,
                       '123:' + 'f' * 31, '123:' + 'f' * 33, '123:garbage', '123:' + 'f' * 32 + ':extra'):
            with self.subTest(suffix=suffix):
                self.assertFalse(gate.valid_attestation(PREFIX + suffix, REPO, 55, HEAD, BASE))

    def test_cross_pr_and_stale_sha_rejected(self):
        token = PREFIX + '123:' + 'f' * 32
        for repo, number, head, base in ((REPO, 56, HEAD, BASE), ('other/repo', 55, HEAD, BASE),
                                         (REPO, 55, 'c' * 40, BASE), (REPO, 55, HEAD, 'd' * 40)):
            self.assertFalse(gate.valid_attestation(token, repo, number, head, base))


class ReplayAndRaceTests(unittest.TestCase):
    def test_same_transport_is_idempotent_update(self):
        identity = PREFIX + '123:' + 'f' * 32
        self.assertEqual(publisher.choose_action([{'id': 7, 'app': {'id': 456}, 'external_id': identity}], identity, 456), ('update', 7))

    def test_different_comment_or_nonce_rejected(self):
        original = PREFIX + '123:' + 'f' * 32
        for attempted in (PREFIX + '124:' + 'f' * 32, PREFIX + '123:' + 'e' * 32):
            with self.subTest(attempted=attempted):
                with self.assertRaises(ValueError):
                    publisher.choose_action([{'id': 7, 'app': {'id': 456}, 'external_id': original}], attempted, 456)

    def test_duplicate_check_runs_fail_closed(self):
        identity = PREFIX + '123:' + 'f' * 32
        checks = [{'id': i, 'app': {'id': 456}, 'external_id': identity} for i in (7, 8)]
        with self.assertRaises(ValueError):
            publisher.choose_action(checks, identity, 456)

    def test_wrong_app_fails_closed(self):
        identity = PREFIX + '123:' + 'f' * 32
        with self.assertRaises(ValueError):
            publisher.choose_action([{'id': 7, 'app': {'id': 999}, 'external_id': identity}], identity, 456)

    def test_local_publisher_rechecks_pr_before_write(self):
        record = {'headSha': HEAD, 'baseSha': BASE, 'verdict': 'APPROVED', 'blockingFindings': [], 'summary': 'ok'}
        with patch.object(local, 'validate_record', side_effect=[(HEAD, BASE), ValueError('stale')]), \
             patch.object(local, 'existing_checks', return_value=[]), \
             patch.object(local.subprocess, 'run') as run:
            with self.assertRaisesRegex(ValueError, 'stale'):
                local.publish_local({'review': record, 'commentId': 123, 'nonce': 'f' * 32}, REPO, 55, '123', 456)
            run.assert_not_called()

    def test_concurrent_empty_reads_are_not_atomic(self):
        # Documents an outstanding race: both workers may independently select create.
        # This test does NOT assert that the current implementation prevents that race.
        self.assertEqual(publisher.choose_action([], 'identity', 456), ('create', None))
        self.assertEqual(publisher.choose_action([], 'identity', 456), ('create', None))


if __name__ == '__main__':
    unittest.main()
