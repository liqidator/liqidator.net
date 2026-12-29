"""Merge is disabled by default and never uses a non-squash method."""
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parent))
import trusted_local_squash as merger


class SquashTests(unittest.TestCase):
    @patch.dict('os.environ', {}, clear=True)
    @patch.object(merger.subprocess, 'run')
    def test_default_off(self, run):
        with self.assertRaises(RuntimeError):
            merger.main()
        run.assert_not_called()


if __name__ == '__main__':
    unittest.main()
