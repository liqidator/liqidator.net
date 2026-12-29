"""Privileged merge tests: default-off, SHA-bound squash and preflight ordering."""
import json
import os
import sys
import unittest
from pathlib import Path
from unittest.mock import patch, Mock
sys.path.insert(0, str(Path(__file__).parent))
import trusted_local_squash as merger

RESULT = {'eligible': True, 'repository': 'example/repo', 'pr': 7, 'head': 'a' * 40}


class SquashTests(unittest.TestCase):
    @patch.dict(os.environ, {}, clear=True)
    @patch.object(merger.subprocess, 'run')
    def test_default_off(self, run):
        with self.assertRaises(RuntimeError):
            merger.preflight()
        run.assert_not_called()

    @patch.dict(os.environ, {'TRUSTED_LOCAL_SQUASH_ENABLED': 'true',
                             'TRUSTED_MERGE_TOKEN': 'fake'}, clear=True)
    @patch.object(merger, 'preflight', side_effect=ValueError('stale'))
    @patch.object(merger.subprocess, 'run')
    def test_failed_preflight_never_merges(self, run, _):
        with self.assertRaises(ValueError):
            merger.merge()
        run.assert_not_called()

    @patch.dict(os.environ, {'TRUSTED_LOCAL_SQUASH_ENABLED': 'true',
                             'TRUSTED_MERGE_TOKEN': 'fake'}, clear=True)
    @patch.object(merger, 'preflight', return_value=RESULT)
    @patch.object(merger.subprocess, 'run', return_value=Mock(stdout='{"merged":true}'))
    def test_squash_only_expected_sha(self, run, _):
        self.assertTrue(merger.merge()['merged'])
        args = run.call_args.args[0]
        self.assertEqual(args[args.index('--method') + 1], 'PUT')
        self.assertEqual(args[-3], 'repos/example/repo/pulls/7/merge')
        payload = json.loads(run.call_args.kwargs['input'])
        self.assertEqual(payload, {'merge_method': 'squash', 'sha': 'a' * 40})

    @patch.dict(os.environ, {'TRUSTED_LOCAL_SQUASH_ENABLED': 'true'}, clear=True)
    @patch.object(merger, 'preflight', return_value=RESULT)
    @patch.object(merger.subprocess, 'run')
    def test_missing_token_never_merges(self, run, _):
        with self.assertRaises(RuntimeError):
            merger.merge()
        run.assert_not_called()


if __name__ == '__main__':
    unittest.main()
