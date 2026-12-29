"""Read-only merge eligibility regression tests."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parent))
import local_merge_eligibility as eligibility

HEAD, BASE = 'a' * 40, 'b' * 40
RECORD = {'repository': 'example/repo', 'pullRequest': 7, 'headSha': HEAD,
          'baseSha': BASE, 'verdict': 'APPROVED', 'blockingFindings': []}
PR = {'state': 'open', 'draft': False, 'mergeable': True, 'mergeable_state': 'clean',
      'head': {'sha': HEAD}, 'base': {'sha': BASE, 'ref': 'main'}}
CHECKS = [{'name': name, 'head_sha': HEAD, 'conclusion': 'success',
           'status': 'completed', 'app': {'id': 42}} for name in ('build', 'secrets')]


class EligibilityTests(unittest.TestCase):
    @patch.dict('os.environ', {'TRUSTED_CI_APP_ID': '42'})
    @patch.object(eligibility, 'parse_comment', return_value={'nonce': 'f' * 32})
    @patch.object(eligibility, 'verify_envelope', return_value=RECORD)
    @patch.object(eligibility, 'pages')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    def test_eligible_read_only(self, verify, gh, pages, signature, parse):
        pages.side_effect = [[{'id': 10, 'body': eligibility.MARKER}],
                             [{'filename': 'src/Main.java'}], CHECKS]
        self.assertTrue(eligibility.evaluate({}, 'key')['eligible'])

    @patch.object(eligibility, 'validate_event', return_value=({**RECORD, 'verdict': 'REJECTED'}, 10, 'f' * 32))
    def test_rejected_never_eligible(self, _):
        with self.assertRaises(ValueError):
            eligibility.evaluate({}, 'key')

    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'pages', return_value=[])
    def test_missing_signed_comment_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            eligibility.evaluate({}, 'key')

    @patch.object(eligibility, 'parse_comment', return_value={'nonce': 'f' * 32})
    @patch.object(eligibility, 'verify_envelope', return_value=RECORD)
    @patch.object(eligibility, 'pages', return_value=[{'id': 10, 'body': eligibility.MARKER},
                                                       {'id': 11, 'body': eligibility.MARKER}])
    def test_duplicate_signed_review_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')

    @patch.object(eligibility, 'parse_comment', side_effect=ValueError('invalid'))
    @patch.object(eligibility, 'pages', return_value=[{'id': 10, 'body': eligibility.MARKER}])
    def test_invalid_signed_comment_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Unverifiable'):
            eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')

    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value={**PR, 'head': {'sha': 'c' * 40}})
    def test_stale_head_rejected(self, *_):
        with self.assertRaises(ValueError):
            eligibility.evaluate({}, 'key')

    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value={**PR, 'draft': True})
    def test_draft_rejected(self, *_):
        with self.assertRaises(ValueError):
            eligibility.evaluate({}, 'key')

    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'tools/local-review/runner.py'}], CHECKS])
    def test_signer_protected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Protected'):
            eligibility.evaluate({}, 'key')

    @patch.dict('os.environ', {'TRUSTED_CI_APP_ID': '42'})
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'src/Main.java'}], CHECKS + [CHECKS[0]]])
    def test_duplicate_ci_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'ambiguous'):
            eligibility.evaluate({}, 'key')

    @patch.dict('os.environ', {'TRUSTED_CI_APP_ID': '99'})
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'src/Main.java'}], CHECKS])
    def test_wrong_ci_app_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Untrusted'):
            eligibility.evaluate({}, 'key')


if __name__ == '__main__':
    unittest.main()
