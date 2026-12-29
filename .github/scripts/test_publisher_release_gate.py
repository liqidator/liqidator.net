"""Negative tests: incomplete publishers must fail without calling GitHub."""
import unittest
from unittest.mock import patch
import opus_review_publisher as api
import publish_local_review as local
import trusted_merge


class PublisherReleaseGateTests(unittest.TestCase):
    def test_api_publisher_fails_closed(self):
        with patch.object(api.subprocess, 'run') as run:
            with self.assertRaises(RuntimeError):
                api.publish({}, 'example/project', 1, 123)
            run.assert_not_called()

    def test_local_publisher_fails_closed(self):
        with patch.object(local.subprocess if hasattr(local, 'subprocess') else api.subprocess, 'run') as run:
            with self.assertRaises(RuntimeError):
                local.publish_local({}, 'example/project', 1, 123, 456)
            run.assert_not_called()

    def test_legacy_choose_action_cannot_create_or_patch(self):
        for checks in ([], [{'id': 123, 'external_id': 'same'}]):
            with self.assertRaises(RuntimeError):
                api.choose_action(checks, 'same', 456)

    def test_v2_attestation_rejected(self):
        head, base = 'a' * 40, 'b' * 40
        external_id = f'opus-review:v2:local:example/project:1:{head}:{base}:123:{"c" * 32}'
        self.assertFalse(trusted_merge.valid_attestation(external_id, 'example/project', 1, head, base))

    def test_v1_attestation_preserved(self):
        head, base = 'a' * 40, 'b' * 40
        external_id = f'opus-review:v1:example/project:1:{head}:{base}:123'
        self.assertTrue(trusted_merge.valid_attestation(external_id, 'example/project', 1, head, base))


if __name__ == '__main__':
    unittest.main()
