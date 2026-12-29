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
    @patch.object(eligibility, 'classify', return_value={'classification': 'candidate'})
    @patch.object(eligibility, 'pages')
    @patch.object(eligibility, 'gh', return_value=PR)
    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    def test_eligible_read_only(self, verify, gh, pages, classify):
        pages.side_effect = [[{'filename': 'src/Main.java'}], CHECKS]
        self.assertTrue(eligibility.evaluate({}, 'key')['eligible'])

    @patch.object(eligibility, 'validate_event', return_value=({**RECORD, 'verdict': 'REJECTED'}, 10, 'f' * 32))
    def test_rejected_never_eligible(self, _):
        with self.assertRaises(ValueError):
            eligibility.evaluate({}, 'key')

    @patch.object(eligibility, 'validate_event', return_value=(RECORD, 10, 'f' * 32))
    @patch.object(eligibility, 'gh', return_value={**PR, 'head': {'sha': 'c' * 40}})
    def test_stale_head_rejected(self, *_):
        with self.assertRaises(ValueError):
            eligibility.evaluate({}, 'key')


if __name__ == '__main__':
    unittest.main()
