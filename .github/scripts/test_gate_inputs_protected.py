"""Gate inputs must require human approval."""
import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from automerge_policy import classify


class GateInputTests(unittest.TestCase):
    def test_build_and_secret_gate_inputs_protected(self):
        for path in ('.gitleaks.toml', 'backend/gradlew', 'backend/gradlew.bat',
                     'backend/gradle/wrapper/gradle-wrapper.jar',
                     'backend/build.gradle.kts', 'backend/settings.gradle.kts',
                     'backend/gradle.properties', 'backend/apps/Dockerfile',
                     'tools/local-review/runner.py'):
            with self.subTest(path=path):
                self.assertEqual(classify([path])['classification'], 'human_required')

    def test_ordinary_source_remains_candidate(self):
        self.assertEqual(classify(['backend/src/main/java/example/Main.java'])['classification'], 'candidate')

if __name__ == '__main__':
    unittest.main()
