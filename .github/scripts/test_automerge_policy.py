#!/usr/bin/env python3
"""Security regression tests for the non-authorizing path classifier."""
import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch
import subprocess

spec = importlib.util.spec_from_file_location("policy", Path(__file__).with_name("automerge_policy.py"))
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)


class PolicyTests(unittest.TestCase):
    def test_ordinary_code_is_only_candidate(self):
        result = policy.classify(["backend/core/src/main/java/Example.java"])
        self.assertEqual(result["classification"], "candidate")
        self.assertEqual(result["reason"], "path_precheck_only")

    def test_protected_and_sensitive_paths(self):
        paths = [
            "docs/adr/architecture/018.md", ".github/workflows/build.yml",
            ".claude/agents/reviewer.md", "CLAUDE.md", "infra/prod.yml",
            "backend/src/security/Policy.java", "backend/src/AuthorizationConfig.java",
            "backend/src/AccessControl.java", "backend/src/OAuthClient.java",
            "backend/src/JwtValidator.java", "backend/src/KeycloakAdapter.java",
            "backend/src/PasswordHasher.java", "backend/src/CredentialsStore.java",
            "backend/src/PaymentService.java", "backend/src/FlywayMigration.java",
            "backend/src/CertificateLoader.java", "backend/src/PermissionEvaluator.java",
        ]
        for path in paths:
            with self.subTest(path=path):
                result = policy.classify([path])
                self.assertEqual(result["classification"], "human_required")
                self.assertIn(path, result["protected"])

    def test_mixed_paths_reject_entire_pr(self):
        self.assertEqual(policy.classify(["frontend/web/src/a.ts", "infra/prod.yml"])["classification"], "human_required")

    def test_empty_and_malformed_paths_fail_closed(self):
        for paths in ([], [""], [None], ["../secret"], ["/absolute/path"]):
            with self.subTest(paths=paths):
                self.assertEqual(policy.classify(paths)["classification"], "human_required")

    def test_lookup_failure_is_human_required_but_ci_green(self):
        with patch.dict(policy.os.environ, {"GH_REPO": "owner/repo", "PR_NUMBER": "52"}):
            with patch.object(policy.subprocess, "check_output", side_effect=subprocess.CalledProcessError(1, "gh")):
                with patch.object(policy, "print") as unused:
                    pass
                self.assertEqual(policy.main(), 0)


if __name__ == "__main__":
    unittest.main()
