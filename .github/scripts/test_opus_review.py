import json
import os
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).parent))
from opus_reviewer import VERDICT_FIELDS, validate_verdict
from opus_review_publisher import choose_action, existing_checks, publish

SHA_A = 'a' * 40
SHA_B = 'b' * 40
EXTERNAL = f'opus-review:v1:o/r:54:{SHA_A}:{SHA_B}:123'
RECORD = {'repository': 'o/r', 'pullRequest': 54, 'headSha': SHA_A, 'baseSha': SHA_B,
          'model': 'claude-opus-test', 'verdict': 'APPROVED',
          'blockingFindings': [], 'warnings': [], 'summary': 'ok'}
PR = {'head': {'sha': SHA_A}, 'base': {'sha': SHA_B}, 'state': 'open'}


def verdict(record=RECORD):
    return {key: record[key] for key in VERDICT_FIELDS}


def check(app=42, external=EXTERNAL, check_id=100):
    return {'name': 'trusted-opus-review', 'id': check_id,
            'app': {'id': app}, 'external_id': external}


class ReviewTests(unittest.TestCase):
    def test_valid_approval(self):
        self.assertEqual(validate_verdict(verdict())['verdict'], 'APPROVED')

    def test_reject_approval_with_blockers(self):
        with self.assertRaises(ValueError):
            validate_verdict({**verdict(), 'blockingFindings': ['bug']})

    def test_reject_malformed(self):
        for value in ({}, {'verdict': 'APPROVED'},
                      {'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': ''}, RECORD):
            with self.subTest(value=value), self.assertRaises(ValueError):
                validate_verdict(value)

    def test_no_existing_check_creates(self):
        self.assertEqual(choose_action([], EXTERNAL, 42), ('create', None))

    def test_same_run_is_idempotent_update(self):
        self.assertEqual(choose_action([check()], EXTERNAL, 42), ('update', 100))

    def test_different_run_is_rejected(self):
        with self.assertRaises(ValueError):
            choose_action([check(external=EXTERNAL[:-3] + '999')], EXTERNAL, 42)

    def test_duplicate_checks_are_rejected(self):
        with self.assertRaises(ValueError):
            choose_action([check(), check(check_id=101)], EXTERNAL, 42)

    def test_untrusted_app_is_rejected(self):
        with self.assertRaises(ValueError):
            choose_action([check(app=999)], EXTERNAL, 42)

    def test_missing_app_configuration_is_rejected(self):
        with self.assertRaises(ValueError):
            choose_action([], EXTERNAL, '')

    def test_invalid_existing_check_id_is_rejected(self):
        with self.assertRaises(ValueError):
            choose_action([check(check_id='100')], EXTERNAL, 42)

    @patch('opus_review_publisher.gh')
    def test_existing_checks_pagination_and_filtering(self, gh):
        page = [check(check_id=i) for i in range(100)]
        gh.side_effect = [{'check_runs': page}, {'check_runs': [
            {'name': 'build', 'id': 200}, check(check_id=201)]}]
        self.assertEqual(len(existing_checks('o/r', SHA_A)), 101)
        self.assertEqual(gh.call_count, 2)

    @patch('opus_review_publisher.gh', return_value={'check_runs': 'invalid'})
    def test_malformed_check_response_is_rejected(self, _):
        with self.assertRaises(ValueError):
            existing_checks('o/r', SHA_A)

    @patch.dict(os.environ, {'TRUSTED_REVIEW_APP_ID': '42'})
    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.gh')
    def test_publisher_creates_only_when_no_check_exists(self, gh, write):
        gh.side_effect = [PR, {'check_runs': []}, PR]
        self.assertTrue(publish(dict(RECORD), 'o/r', 54, 123))
        command = write.call_args.args[0]
        self.assertEqual(command[3], 'POST')
        self.assertIn('repos/o/r/check-runs', command)

    @patch.dict(os.environ, {'TRUSTED_REVIEW_APP_ID': '42'})
    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.gh')
    def test_publisher_updates_same_run(self, gh, write):
        gh.side_effect = [PR, {'check_runs': [check()]}, PR]
        self.assertTrue(publish(dict(RECORD), 'o/r', 54, 123))
        command = write.call_args.args[0]
        self.assertEqual(command[3], 'PATCH')
        self.assertIn('repos/o/r/check-runs/100', command)

    @patch.dict(os.environ, {'TRUSTED_REVIEW_APP_ID': '42'})
    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.gh')
    def test_publisher_duplicate_never_writes(self, gh, write):
        gh.side_effect = [PR, {'check_runs': [check(), check(check_id=101)]}]
        with self.assertRaises(ValueError):
            publish(dict(RECORD), 'o/r', 54, 123)
        write.assert_not_called()

    @patch.dict(os.environ, {'TRUSTED_REVIEW_APP_ID': '42'})
    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.gh')
    def test_rejection_publishes_failure(self, gh, write):
        gh.side_effect = [PR, {'check_runs': []}, PR]
        record = {**RECORD, 'verdict': 'REJECTED', 'blockingFindings': ['bug']}
        self.assertFalse(publish(record, 'o/r', 54, 123))
        self.assertEqual(json.loads(write.call_args.kwargs['input'])['conclusion'], 'failure')

    def test_other_pr_rejected(self):
        with self.assertRaises(ValueError):
            publish({**RECORD, 'pullRequest': 99}, 'o/r', 54, 123)

    def test_unknown_record_field_rejected(self):
        with self.assertRaises(ValueError):
            publish({**RECORD, 'unexpected': True}, 'o/r', 54, 123)


if __name__ == '__main__':
    unittest.main()
