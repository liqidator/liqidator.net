"""Read-only merge eligibility and historical-review regression tests."""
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
TRUSTED = {'TRUSTED_LOCAL_REVIEW_AUTHOR': 'review-bot', 'TRUSTED_CI_APP_ID': '42'}
EVENT = {'comment': {'user': {'login': 'review-bot'}}}

def comment(id, author='review-bot'):
    return {'id': id, 'body': eligibility.MARKER, 'user': {'login': author}}

class EligibilityTests(unittest.TestCase):
    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'parse_comment', return_value={'nonce': 'f' * 32, 'issuedAt': 100})
    @patch.object(eligibility, 'verify_envelope', return_value=RECORD)
    @patch.object(eligibility, 'pages')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    def test_eligible_read_only(self, verify, gh, pages, signature, parse):
        pages.side_effect = [[comment(10)], [{'filename': 'src/Main.java'}], CHECKS]
        self.assertTrue(eligibility.evaluate(EVENT, 'key')['eligible'])
        signature.assert_called_once_with({'nonce': 'f' * 32, 'issuedAt': 100}, 'key', now=100)

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=({**RECORD, 'verdict': 'REJECTED'}, 10, 'f' * 32))
    def test_rejected_never_eligible(self, _):
        with self.assertRaises(ValueError):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'pages', return_value=[])
    def test_missing_signed_comment_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'parse_comment', return_value={'nonce': 'f' * 32, 'issuedAt': 100})
    @patch.object(eligibility, 'verify_envelope', return_value=RECORD)
    @patch.object(eligibility, 'pages', return_value=[comment(10), comment(11)])
    def test_duplicate_signed_review_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'parse_comment', side_effect=ValueError('invalid'))
    @patch.object(eligibility, 'pages', return_value=[comment(10)])
    def test_invalid_trusted_comment_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Unverifiable'):
            eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'parse_comment', return_value={'nonce': 'f' * 32, 'issuedAt': 100})
    @patch.object(eligibility, 'verify_envelope', return_value=RECORD)
    @patch.object(eligibility, 'pages', return_value=[comment(99, 'attacker'), comment(10)])
    def test_untrusted_malformed_marker_ignored(self, *_):
        eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'parse_comment', side_effect=[{'issuedAt': 50, 'nonce': '0' * 32}, {'issuedAt': 100, 'nonce': 'f' * 32}])
    @patch.object(eligibility, 'verify_envelope', side_effect=[{**RECORD, 'headSha': 'c' * 40}, RECORD])
    @patch.object(eligibility, 'pages', return_value=[comment(9), comment(10)])
    def test_expired_old_head_does_not_block(self, pages, verify, parse):
        eligibility.check_unique_review('example/repo', 7, HEAD, BASE, 10, 'f' * 32, 'key')
        self.assertEqual(verify.call_args_list[0].kwargs['now'], 50)

    def test_untrusted_event_rejected_before_validation(self):
        with patch.dict('os.environ', TRUSTED), patch.object(eligibility, 'validate_event') as validate:
            with self.assertRaisesRegex(ValueError, 'Untrusted review author'):
                eligibility.evaluate({'comment': {'user': {'login': 'attacker'}}}, 'key')
            validate.assert_not_called()

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value={**PR, 'head': {'sha': 'c' * 40}})
    def test_stale_head_rejected(self, *_):
        with self.assertRaises(ValueError):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value={**PR, 'draft': True})
    def test_draft_rejected(self, *_):
        with self.assertRaises(ValueError):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'tools/local-review/runner.py'}], CHECKS])
    def test_signer_protected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Protected'):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', TRUSTED)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'src/Main.java'}], CHECKS + [CHECKS[0]]])
    def test_duplicate_ci_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'ambiguous'):
            eligibility.evaluate(EVENT, 'key')

    @patch.dict('os.environ', {**TRUSTED, 'TRUSTED_CI_APP_ID': '99'})
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'check_unique_review')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'pages', side_effect=[[{'filename': 'src/Main.java'}], CHECKS])
    def test_wrong_ci_app_rejected(self, *_):
        with self.assertRaisesRegex(ValueError, 'Untrusted'):
            eligibility.evaluate(EVENT, 'key')

if __name__ == '__main__':
    unittest.main()
