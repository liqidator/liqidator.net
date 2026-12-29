import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from verify_review_artifact import verify

DIGEST = 'sha256:' + 'a' * 64
RUN = {'id': 123, 'event': 'workflow_dispatch', 'repository': {'full_name': 'o/r'}, 'path': '.github/workflows/trusted-opus-review.yml', 'head_branch': 'main', 'head_sha': 'b'*40}
ARTIFACT = {'id': 456, 'name': 'opus-review-123', 'expired': False, 'workflow_run': {'id': 123}, 'digest': DIGEST}

class ProvenanceTests(unittest.TestCase):
    def check(self, run=RUN, artifacts=None, digest=DIGEST):
        return verify(run, [ARTIFACT] if artifacts is None else artifacts, repo='o/r', run_id='123', artifact_id='456', artifact_name='opus-review-123', digest=digest, workflow_path='.github/workflows/trusted-opus-review.yml')

    def test_valid(self):
        self.assertTrue(self.check())

    def test_wrong_run(self):
        with self.assertRaises(ValueError):
            self.check({**RUN, 'id': 999})

    def test_wrong_workflow(self):
        with self.assertRaises(ValueError):
            self.check({**RUN, 'path': '.github/workflows/other.yml'})

    def test_wrong_branch(self):
        with self.assertRaises(ValueError):
            self.check({**RUN, 'head_branch': 'feature/evil'})

    def test_wrong_digest(self):
        with self.assertRaises(ValueError):
            self.check(digest='sha256:' + 'b'*64)

    def test_wrong_artifact_run(self):
        with self.assertRaises(ValueError):
            self.check(artifacts=[{**ARTIFACT, 'workflow_run': {'id': 999}}])

    def test_duplicate(self):
        with self.assertRaises(ValueError):
            self.check(artifacts=[ARTIFACT, ARTIFACT])

if __name__ == '__main__':
    unittest.main()
