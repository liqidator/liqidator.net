"""Validation tests and negative checks for disabled review publishing."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).parent))
from opus_reviewer import VERDICT_FIELDS, validate_verdict
from opus_review_publisher import choose_action, existing_checks, publish, validate_record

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

    def test_no_check_does_not_authorize_creation(self):
        with self.assertRaises(RuntimeError):
            choose_action([], EXTERNAL, 42)

    def test_same_run_cannot_patch(self):
        with self.assertRaises(RuntimeError):
            choose_action([check()], EXTERNAL, 42)

    def test_other_run_cannot_patch(self):
        with self.assertRaises(RuntimeError):
            choose_action([check(external=EXTERNAL[:-3] + '999')], EXTERNAL, 42)

    def test_duplicates_cannot_publish(self):
        with self.assertRaises(RuntimeError):
            choose_action([check(), check(check_id=101)], EXTERNAL, 42)

    def test_wrong_app_cannot_publish(self):
        with self.assertRaises(RuntimeError):
            choose_action([check(app=999)], EXTERNAL, 42)

    def test_missing_app_cannot_publish(self):
        with self.assertRaises(RuntimeError):
            choose_action([], EXTERNAL, '')

    def test_invalid_check_id_cannot_publish(self):
        with self.assertRaises(RuntimeError):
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

    @patch('opus_review_publisher.gh', return_value=PR)
    def test_valid_record(self, _):
        self.assertEqual(validate_record(dict(RECORD), 'o/r', 54), (SHA_A, SHA_B))

    @patch('opus_review_publisher.gh', return_value=PR)
    def test_other_pr_rejected(self, _):
        with self.assertRaises(ValueError):
            validate_record({**RECORD, 'pullRequest': 99}, 'o/r', 54)

    @patch('opus_review_publisher.gh', return_value=PR)
    def test_unknown_record_field_rejected(self, _):
        with self.assertRaises(ValueError):
            validate_record({**RECORD, 'unexpected': True}, 'o/r', 54)

    def test_api_publisher_never_writes_for_any_verdict(self):
        with patch('opus_review_publisher.subprocess.run') as write:
            for record in (dict(RECORD), {**RECORD, 'verdict': 'REJECTED', 'blockingFindings': ['bug']}):
                with self.subTest(verdict=record['verdict']), self.assertRaises(RuntimeError):
                    publish(record, 'o/r', 54, 123)
            write.assert_not_called()


if __name__ == '__main__':
    unittest.main()
