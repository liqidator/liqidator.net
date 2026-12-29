"""End-to-end simulation of the privileged merge entrypoint, without real GitHub writes."""
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).parent))
import trusted_local_squash as merge

HEAD = 'a' * 40
BASE = 'b' * 40
ELIGIBLE = {'eligible': True, 'repository': 'example/repo', 'pr': 77, 'head': HEAD, 'base': BASE}
EVENT = {'repository': {'full_name': 'example/repo'}, 'issue': {'number': 77}}


class MergeJobE2ETests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.event_file = Path(self.tmp.name) / 'event.json'
        self.event_file.write_text(json.dumps(EVENT))
        self.env = {'GITHUB_EVENT_PATH': str(self.event_file), 'GITHUB_REPOSITORY': 'example/repo',
                    'LOCAL_REVIEW_PUBLIC_KEY': 'test-key', 'TRUSTED_LOCAL_SQUASH_ENABLED': 'true',
                    'TRUSTED_MERGE_TOKEN': 'fake-token'}

    def test_valid_review_squashes_with_expected_head(self):
        with patch.dict(os.environ, self.env, clear=True), \
             patch.object(merge, 'evaluate', return_value=ELIGIBLE) as evaluate, \
             patch.object(merge.subprocess, 'run', return_value=Mock(stdout='{"merged":true}')) as run:
            self.assertTrue(merge.merge()['merged'])
            evaluate.assert_called_once()
            self.assertEqual(json.loads(run.call_args.kwargs['input']),
                             {'merge_method': 'squash', 'sha': HEAD})
            self.assertEqual(run.call_args.kwargs['env']['GH_TOKEN'], 'fake-token')

    def test_invalid_signature_expired_replay_or_stale_head_never_merges(self):
        for reason in ('invalid signature', 'expired', 'replay', 'stale head', 'CI failed', 'protected path'):
            with self.subTest(reason=reason), patch.dict(os.environ, self.env, clear=True), \
                 patch.object(merge, 'evaluate', side_effect=ValueError(reason)), \
                 patch.object(merge.subprocess, 'run') as run:
                with self.assertRaises(ValueError):
                    merge.merge()
                run.assert_not_called()

    def test_wrong_event_repository_rejected(self):
        self.event_file.write_text(json.dumps({'repository': {'full_name': 'other/repo'}}))
        with patch.dict(os.environ, self.env, clear=True), \
             patch.object(merge, 'evaluate') as evaluate, \
             patch.object(merge.subprocess, 'run') as run:
            with self.assertRaises(ValueError):
                merge.merge()
            evaluate.assert_not_called()
            run.assert_not_called()

    def test_missing_token_never_merges(self):
        env = {k: v for k, v in self.env.items() if k != 'TRUSTED_MERGE_TOKEN'}
        with patch.dict(os.environ, env, clear=True), \
             patch.object(merge, 'evaluate', return_value=ELIGIBLE), \
             patch.object(merge.subprocess, 'run') as run:
            with self.assertRaises(RuntimeError):
                merge.merge()
            run.assert_not_called()

    def test_merge_api_failure_does_not_retry(self):
        import subprocess
        with patch.dict(os.environ, self.env, clear=True), \
             patch.object(merge, 'evaluate', return_value=ELIGIBLE), \
             patch.object(merge.subprocess, 'run', side_effect=subprocess.CalledProcessError(1, 'gh')) as run:
            with self.assertRaises(subprocess.CalledProcessError):
                merge.merge()
            run.assert_called_once()

    def test_default_off(self):
        env = {k: v for k, v in self.env.items() if k != 'TRUSTED_LOCAL_SQUASH_ENABLED'}
        with patch.dict(os.environ, env, clear=True), patch.object(merge.subprocess, 'run') as run:
            with self.assertRaises(RuntimeError):
                merge.merge()
            run.assert_not_called()


if __name__ == '__main__':
    unittest.main()
