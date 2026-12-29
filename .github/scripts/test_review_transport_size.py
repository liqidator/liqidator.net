"""Regression tests for signed review transport limits."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parent))
import hybrid_review


class TransportSizeTests(unittest.TestCase):
    def test_oversized_record_rejected_before_signing(self):
        record = {key: None for key in hybrid_review.RECORD_FIELDS}
        record.update(repository='example/repo', pullRequest=7,
                      headSha='a' * 40, baseSha='b' * 40,
                      model='claude-opus-test')
        # Bypass semantic verdict validation only to isolate the byte cap.
        for key in hybrid_review.VERDICT_FIELDS:
            record[key] = 'x' * 18000
        with patch.object(hybrid_review, 'validate_verdict'):
            with self.assertRaisesRegex(ValueError, 'too large'):
                hybrid_review.validate_review(record)

    def test_small_record_is_accepted_by_size_gate(self):
        record = {key: '' for key in hybrid_review.RECORD_FIELDS}
        record.update(repository='example/repo', pullRequest=7,
                      headSha='a' * 40, baseSha='b' * 40,
                      model='claude-opus-test')
        with patch.object(hybrid_review, 'validate_verdict'):
            self.assertIs(hybrid_review.validate_review(record), record)


if __name__ == '__main__':
    unittest.main()
