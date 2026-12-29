#!/usr/bin/env python3
"""Unit tests for the conservative, non-authorizing classifier."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("policy", Path(__file__).with_name("automerge_policy.py"))
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)


class PolicyTests(unittest.TestCase):
    def test_candidate_is_not_authorization(self):
        self.assertEqual(policy.classify(["backend/core/src/main/java/Example.java"])["classification"], "candidate")

    def test_adr_requires_human(self):
        self.assertEqual(policy.classify(["docs/adr/architecture/018.md"])["classification"], "human_required")

    def test_workflow_requires_human(self):
        self.assertEqual(policy.classify([".github/workflows/build.yml"])["classification"], "human_required")

    def test_security_path_requires_human(self):
        self.assertEqual(policy.classify(["backend/src/security/Policy.java"])["classification"], "human_required")

    def test_missing_files_requires_human(self):
        self.assertEqual(policy.classify([])["classification"], "human_required")

    def test_mixed_paths_requires_human(self):
        self.assertEqual(policy.classify(["frontend/web/src/a.ts", "infra/prod.yml"])["classification"], "human_required")


if __name__ == "__main__":
    unittest.main()
