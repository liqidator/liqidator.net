"""Integration-style provenance checks with mocked GitHub REST payloads."""
import json
import os
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parent))
import verify_review_artifact as provenance

SHA = 'b' * 40
DIGEST = 'sha256:' + 'a' * 64
RUN = {'id': 123, 'event': 'workflow_dispatch', 'repository': {'full_name': 'o/r'},
       'path': '.github/workflows/trusted-opus-review.yml', 'head_branch': 'main', 'head_sha': SHA}
ARTIFACT = {'id': 456, 'name': 'opus-review-123', 'expired': False,
            'workflow_run': {'id': 123}, 'digest': DIGEST}
ENV = {'GH_REPO': 'o/r', 'GITHUB_RUN_ID': '123', 'REVIEW_ARTIFACT_ID': '456',
       'REVIEW_ARTIFACT_DIGEST': DIGEST, 'EXPECTED_WORKFLOW_SHA': SHA}

class ProvenanceIntegrationTests(unittest.TestCase):
    @patch.dict(os.environ, ENV)
    @patch('verify_review_artifact.subprocess.check_output')
    def test_github_payloads_allow_valid_run(self, gh):
        gh.side_effect = [json.dumps(RUN), json.dumps(ARTIFACT)]
        provenance.main()
        self.assertEqual(gh.call_count, 2)
        self.assertEqual(gh.call_args_list[0].args[0], ['gh', 'api', 'repos/o/r/actions/runs/123'])
        self.assertEqual(gh.call_args_list[1].args[0], ['gh', 'api', 'repos/o/r/actions/artifacts/456'])

    @patch.dict(os.environ, ENV)
    @patch('verify_review_artifact.subprocess.check_output')
    def test_mismatched_artifact_run_fails(self, gh):
        gh.side_effect = [json.dumps(RUN), json.dumps({**ARTIFACT, 'workflow_run': {'id': 999}})]
        with self.assertRaises(ValueError): provenance.main()

    @patch.dict(os.environ, ENV)
    @patch('verify_review_artifact.subprocess.check_output')
    def test_mismatched_workflow_sha_fails(self, gh):
        gh.side_effect = [json.dumps({**RUN, 'head_sha': 'c' * 40}), json.dumps(ARTIFACT)]
        with self.assertRaises(ValueError): provenance.main()

    @patch.dict(os.environ, ENV)
    @patch('verify_review_artifact.subprocess.check_output')
    def test_missing_digest_fails(self, gh):
        gh.side_effect = [json.dumps(RUN), json.dumps({**ARTIFACT, 'digest': None})]
        with self.assertRaises(ValueError): provenance.main()

if __name__ == '__main__':
    unittest.main()
