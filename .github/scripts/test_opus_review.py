import unittest
from unittest.mock import patch
import sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from opus_reviewer import validate_verdict
from opus_review_publisher import publish

SHA_A = 'a' * 40
SHA_B = 'b' * 40


class ReviewTests(unittest.TestCase):
    def test_valid_approval(self):
        self.assertEqual(validate_verdict({'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': 'ok'})['verdict'], 'APPROVED')

    def test_reject_approval_with_blockers(self):
        with self.assertRaises(ValueError):
            validate_verdict({'verdict': 'APPROVED', 'blockingFindings': ['bug'], 'warnings': [], 'summary': 'ok'})

    def test_reject_malformed(self):
        for value in ({}, {'verdict': 'APPROVED'}, {'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': ''}):
            with self.assertRaises(ValueError):
                validate_verdict(value)

    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.subprocess.check_output')
    def test_publisher_approval(self, get, post):
        get.return_value = '{"head":{"sha":"' + SHA_A + '"},"base":{"sha":"' + SHA_B + '"},"state":"open"}'
        record = {'repository': 'o/r', 'pullRequest': 54, 'headSha': SHA_A, 'baseSha': SHA_B, 'model': 'claude-opus-test', 'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': 'ok'}
        self.assertTrue(publish(record, 'o/r', 54, 123))
        self.assertTrue(post.called)
        record['headSha'] = SHA_B
        with self.assertRaises(ValueError):
            publish(record, 'o/r', 54, 123)

    @patch('opus_review_publisher.subprocess.run')
    @patch('opus_review_publisher.subprocess.check_output')
    def test_rejection_publishes_failure(self, get, post):
        get.return_value = '{"head":{"sha":"' + SHA_A + '"},"base":{"sha":"' + SHA_B + '"},"state":"open"}'
        record = {'repository': 'o/r', 'pullRequest': 54, 'headSha': SHA_A, 'baseSha': SHA_B, 'model': 'claude-opus-test', 'verdict': 'REJECTED', 'blockingFindings': ['bug'], 'warnings': [], 'summary': 'no'}
        self.assertFalse(publish(record, 'o/r', 54, 123))
        self.assertIn('"failure"', post.call_args.kwargs['input'])

    def test_other_pr_rejected(self):
        with self.assertRaises(ValueError):
            publish({'repository': 'o/r', 'pullRequest': 99}, 'o/r', 54, 123)


if __name__ == '__main__':
    unittest.main()
