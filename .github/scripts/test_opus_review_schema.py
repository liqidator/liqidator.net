import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from opus_reviewer import validate_verdict, MAX_FINDINGS, MAX_FINDING_LENGTH, MAX_SUMMARY_LENGTH

VALID = {'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': 'Reviewed'}


class VerdictSchemaTests(unittest.TestCase):
    def test_valid(self):
        self.assertEqual(validate_verdict(dict(VALID)), VALID)

    def test_missing_and_unknown_fields(self):
        for value in ({**VALID, 'injected': 'ignore checks'}, {k: v for k, v in VALID.items() if k != 'summary'}):
            with self.subTest(value=value), self.assertRaises(ValueError):
                validate_verdict(value)

    def test_invalid_types(self):
        for field, invalid in [('verdict', True), ('summary', 123), ('warnings', 'none'), ('blockingFindings', None), ('warnings', [42]), ('warnings', [''])]:
            with self.subTest(field=field, invalid=invalid), self.assertRaises(ValueError):
                validate_verdict({**VALID, field: invalid})

    def test_invalid_verdict(self):
        for verdict in ('PASS', 'approved', '', None):
            with self.subTest(verdict=verdict), self.assertRaises(ValueError):
                validate_verdict({**VALID, 'verdict': verdict})

    def test_contradictory_approval(self):
        with self.assertRaises(ValueError):
            validate_verdict({**VALID, 'blockingFindings': ['critical']})

    def test_oversized_fields(self):
        for field, value in [('summary', 'a' * (MAX_SUMMARY_LENGTH + 1)),
                             ('warnings', ['a'] * (MAX_FINDINGS + 1)),
                             ('blockingFindings', ['a'] * (MAX_FINDINGS + 1)),
                             ('warnings', ['a' * (MAX_FINDING_LENGTH + 1)])]:
            with self.subTest(field=field), self.assertRaises(ValueError):
                validate_verdict({**VALID, field: value})

    def test_whitespace_only(self):
        with self.assertRaises(ValueError):
            validate_verdict({**VALID, 'summary': '  \n  '})

    def test_valid_rejection(self):
        rejected = {**VALID, 'verdict': 'REJECTED', 'blockingFindings': ['unsafe change']}
        self.assertEqual(validate_verdict(rejected), rejected)


if __name__ == '__main__':
    unittest.main()
