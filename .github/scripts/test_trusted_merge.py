#!/usr/bin/env python3
"""Fail-closed tests for trusted CI provenance and Opus review binding."""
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
BASE = "b" * 40
CI_APP = 123
REVIEW_APP = 456
REPO = "owner/repo"


def pr(**kwargs):
    item = {"number": 53, "state": "open", "draft": False, "base": {"ref": "main", "sha": BASE},
            "head": {"sha": SHA}, "mergeable": True, "mergeable_state": "clean"}
    item.update(kwargs)
    return item


def check(name, app=CI_APP, sha=SHA, conclusion="success", external_id=None):
    return {"name": name, "head_sha": sha, "status": "completed", "conclusion": conclusion,
            "app": {"id": app}, "external_id": external_id}


class GateTests(unittest.TestCase):
    def setUp(self):
        self.files = ["backend/core/src/main/java/Example.java"]
        self.checks = [check("build"), check("secrets"), check("trusted-opus-review", app=REVIEW_APP,
            external_id=f"opus-review:v1:{REPO}:53:{SHA}:{BASE}:run-123")]

    def decide(self, item=None, files=None, checks=None, ci=CI_APP, review=REVIEW_APP):
        return gate.decide(item if item is not None else pr(), files if files is not None else self.files,
            checks if checks is not None else self.checks, ci_app_id=ci, trusted_app_id=review, repository=REPO)[0]

    def test_candidate_is_not_authorization(self):
        self.assertEqual(self.decide(), "CANDIDATE")

    def test_draft_and_wrong_base(self):
        self.assertEqual(self.decide(pr(draft=True)), "HUMAN_REQUIRED")
        self.assertEqual(self.decide(pr(base={"ref": "develop", "sha": BASE})), "HUMAN_REQUIRED")

    def test_unstable_and_unknown_mergeability(self):
        self.assertEqual(self.decide(pr(mergeable=None)), "WAITING")
        self.assertEqual(self.decide(pr(mergeable_state="unstable")), "WAITING")

    def test_protected_paths(self):
        self.assertEqual(self.decide(files=[".github/workflows/build.yml"]), "HUMAN_REQUIRED")

    def test_ci_missing_failed_wrong_app_and_stale_sha(self):
        variants = [self.checks[1:], [check("build", conclusion="failure"), *self.checks[1:]],
                    [check("build", app=999), *self.checks[1:]],
                    [check("build", sha="c" * 40), *self.checks[1:]]]
        for checks in variants:
            with self.subTest(checks=checks):
                self.assertEqual(self.decide(checks=checks), "WAITING")

    def test_duplicate_ci_check_fails_closed(self):
        self.assertEqual(self.decide(checks=[*self.checks, check("build")]), "WAITING")

    def test_review_wrong_app_or_stale_sha(self):
        for changed in (check("trusted-opus-review", app=999), check("trusted-opus-review", app=REVIEW_APP, sha="c" * 40)):
            self.assertEqual(self.decide(checks=[*self.checks[:2], changed]), "WAITING")

    def test_review_wrong_pr_or_base(self):
        for external_id in (f"opus-review:v1:{REPO}:52:{SHA}:{BASE}:run-123",
                            f"opus-review:v1:{REPO}:53:{SHA}:{'c'*40}:run-123", None):
            with self.subTest(external_id=external_id):
                changed = check("trusted-opus-review", app=REVIEW_APP, external_id=external_id)
                self.assertEqual(self.decide(checks=[*self.checks[:2], changed]), "WAITING")

    def test_duplicate_review(self):
        self.assertEqual(self.decide(checks=[*self.checks, self.checks[2]]), "WAITING")

    def test_missing_app_configuration(self):
        self.assertEqual(self.decide(ci=None), "WAITING")
        self.assertEqual(self.decide(review=None), "WAITING")

    def test_pr_changes_during_evaluation(self):
        responses = [pr(), [{"filename": self.files[0]}], {"check_runs": self.checks}, pr(head={"sha": "c" * 40})]
        with patch.object(gate, "gh", side_effect=responses):
            self.assertEqual(gate.evaluate(REPO, 53)["reason"], "pr_changed_during_evaluation")

    def test_rename_from_protected_path(self):
        renamed = {"filename": self.files[0], "previous_filename": ".github/workflows/build.yml"}
        with patch.object(gate, "gh", side_effect=[pr(), [renamed], {"check_runs": self.checks}, pr()]):
            self.assertEqual(gate.evaluate(REPO, 53)["reason"], "protected_or_invalid_files")

    def test_api_error_fails_closed(self):
        with patch.object(gate, "gh", side_effect=OSError("network")):
            self.assertEqual(gate.evaluate(REPO, 53)["decision"], "BLOCKED")

    def test_invalid_input(self):
        self.assertEqual(gate.evaluate("bad", "-1")["decision"], "BLOCKED")


if __name__ == "__main__":
    unittest.main()
