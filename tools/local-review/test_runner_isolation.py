"""Regression tests for the local reviewer's Claude CLI isolation contract."""
import importlib.util
import os
import unittest
from pathlib import Path
from unittest.mock import patch

RUNNER = Path(__file__).with_name('runner.py')
spec = importlib.util.spec_from_file_location('local_review_runner', RUNNER)
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class IsolationTests(unittest.TestCase):
    def test_required_isolation_flags(self):
        cmd = runner.build_claude_command('claude-opus-5-6')
        for flag in ('--restricted', '--disable-slash-commands', '--strict-mcp-config'):
            self.assertEqual(cmd.count(flag), 1)
        self.assertEqual(cmd[cmd.index('--tools') + 1], '')
        self.assertEqual(cmd[cmd.index('--max-turns') + 1], '1')
        self.assertNotIn('--bare', cmd)

    def test_non_opus_model_rejected(self):
        with self.assertRaises(ValueError):
            runner.build_claude_command('claude-sonnet-4')

    def test_user_skills_do_not_block_restricted_mode(self):
        with patch.object(runner.os, 'geteuid', return_value=1000), \
             patch.dict(os.environ, {}, clear=True):
            runner.check_reviewer_environment()

    def test_auth_override_rejected(self):
        with patch.object(runner.os, 'geteuid', return_value=1000), \
             patch.dict(os.environ, {'ANTHROPIC_API_KEY': 'test'}, clear=True):
            with self.assertRaises(ValueError):
                runner.check_reviewer_environment()

    def test_root_rejected(self):
        with patch.object(runner.os, 'geteuid', return_value=0), \
             patch.dict(os.environ, {}, clear=True):
            with self.assertRaises(ValueError):
                runner.check_reviewer_environment()


if __name__ == '__main__':
    unittest.main()
