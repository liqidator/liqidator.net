#!/usr/bin/env python3
"""Fail-closed regression tests for the trusted merge evaluator."""
import importlib.util
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

ROOT = Path(__file__).parent
sys.path.insert(0, str(ROOT))
spec = importlib.util.spec_from_file_location("trusted_merge", ROOT / "trusted_merge.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)
SHA = "a" * 40
APP = 12345


def pr(**kwargs):
    value = {"state": "open", "draft": False, "base": {"ref": "main"}, "head": {"sha": SHA}, "mergeable": True, "mergeable_state": "clean"}
    value.update(kwargs)
    return value


def check(name, *, conclusion="success", sha=SHA, app=APP):
    return {"name": name, "head_sha": sha, "status": "completed", "conclusion": conclusion, "app": {"id": app}}


class GateTests(unittest.TestCase):
    def setUp(self):
        self.files = ["backend/core/src/main/java/Example.java"]
        self.checks = [check("build"), check("secrets"), check("trusted-opus-review")]

    def decide(self, item=None, files=None, checks=None, app=APP):
        return gate.decide(item if item is not None else pr(), files if files is not None else self.files,
                           checks if checks is not None else self.checks, trusted_app_id=app)

    def test_valid_precheck_never_returns_eligible(self):
        self.assertEqual(self.decide()[0], "CANDIDATE")

    def test_draft_and_wrong_base(self):
        self.assertEqual(self.decide(pr(draft=True))[0], "HUMAN_REQUIRED")
        self.assertEqual(self.decide(pr(base={"ref": "develop"}))[0], "HUMAN_REQUIRED")

    def test_unconfirmed_mergeability(self):
        self.assertEqual(self.decide(pr(mergeable=None))[0], "WAITING")

    def test_protected_path(self):
        self.assertEqual(self.decide(files=[".github/workflows/build.yml"])[0], "HUMAN_REQUIRED")

    def test_missing_and_failed_checks(self):
        self.assertEqual(self.decide(checks=self.checks[1:])[0], "WAITING")
        self.assertEqual(self.decide(checks=[check("build", conclusion="failure"), *self.checks[1:]])[0], "WAITING")

    def test_stale_sha_and_wrong_app_review(self):
        self.assertEqual(self.decide(checks=[*self.checks[:2], check("trusted-opus-review", sha="b" * 40)])[0], "WAITING")
        self.assertEqual(self.decide(checks=[*self.checks[:2], check("trusted-opus-review", app=999)])[0], "WAITING")

    def test_missing_app_configuration(self):
        self.assertEqual(self.decide(app=None)[0], "WAITING")

    def test_ambiguous_review(self):
        self.assertEqual(self.decide(checks=[*self.checks, check("trusted-opus-review")])[0], "WAITING")

    def test_lookup_error_fails_closed(self):
        with patch.object(gate, "gh", side_effect=OSError("network")):
            self.assertEqual(gate.evaluate("liqidator/liqidator.net", 52)["decision"], "BLOCKED")

    def test_invalid_input(self):
        self.assertEqual(gate.evaluate("bad", "-1")["decision"], "BLOCKED")


if __name__ == "__main__":
    unittest.main()
