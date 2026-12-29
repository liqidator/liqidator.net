import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from verify_review_artifact import verify

DIGEST = 'sha256:' + 'a' * 64
SHA = 'b' * 40
RUN = {'id': 123, 'event': 'workflow_dispatch', 'repository': {'full_name': 'o/r'}, 'path': '.github/workflows/trusted-opus-review.yml', 'head_branch': 'main', 'head_sha': SHA}
ARTIFACT = {'id': 456, 'name': 'opus-review-123', 'expired': False, 'workflow_run': {'id': 123}, 'digest': DIGEST}

class ProvenanceTests(unittest.TestCase):
    def check(self, run=None, artifacts=None, digest=DIGEST, expected_sha=SHA, repo='o/r', run_id='123', artifact_id='456'):
        return verify(RUN if run is None else run, [ARTIFACT] if artifacts is None else artifacts,
                      repo=repo, run_id=run_id, artifact_id=artifact_id,
                      artifact_name='opus-review-123', digest=digest,
                      workflow_path='.github/workflows/trusted-opus-review.yml', expected_sha=expected_sha)

    def test_valid(self):
        self.assertTrue(self.check())

    def test_wrong_run(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'id': 999})

    def test_wrong_event(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'event': 'pull_request_target'})

    def test_wrong_repo(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'repository': {'full_name': 'evil/r'}})

    def test_wrong_workflow(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'path': '.github/workflows/other.yml'})

    def test_wrong_branch(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'head_branch': 'feature/evil'})

    def test_wrong_sha(self):
        with self.assertRaises(ValueError): self.check(run={**RUN, 'head_sha': 'c' * 40})

    def test_missing_expected_sha(self):
        with self.assertRaises(ValueError): self.check(expected_sha='')

    def test_wrong_digest(self):
        with self.assertRaises(ValueError): self.check(digest='sha256:' + 'c' * 64)

    def test_invalid_digest(self):
        with self.assertRaises(ValueError): self.check(digest='invalid')

    def test_wrong_artifact_run(self):
        with self.assertRaises(ValueError): self.check(artifacts=[{**ARTIFACT, 'workflow_run': {'id': 999}}])

    def test_wrong_artifact_name(self):
        with self.assertRaises(ValueError): self.check(artifacts=[{**ARTIFACT, 'name': 'wrong'}])

    def test_expired(self):
        with self.assertRaises(ValueError): self.check(artifacts=[{**ARTIFACT, 'expired': True}])

    def test_duplicate(self):
        with self.assertRaises(ValueError): self.check(artifacts=[ARTIFACT, ARTIFACT])

    def test_missing_artifact(self):
        with self.assertRaises(ValueError): self.check(artifacts=[])

    def test_invalid_artifacts(self):
        with self.assertRaises(ValueError): self.check(artifacts=None if False else ['bad'])

    def test_wrong_artifact_id(self):
        with self.assertRaises(ValueError): self.check(artifact_id='999')

if __name__ == '__main__':
    unittest.main()
