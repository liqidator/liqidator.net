import base64
import json
import sys
import time
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).parent))
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from cryptography.hazmat.primitives import serialization
from hybrid_review import canonical
from local_review_transport import MARKER, parse_comment, validate_event


class TransportTests(unittest.TestCase):
    def setUp(self):
        key = Ed25519PrivateKey.generate()
        self.pub = base64.b64encode(key.public_key().public_bytes(encoding=serialization.Encoding.Raw, format=serialization.PublicFormat.Raw)).decode()
        now = int(time.time())
        self.env = {'schemaVersion': 1, 'provider': 'local', 'issuedAt': now, 'expiresAt': now + 300, 'nonce': 'b'*32,
                    'review': {'repository': 'sample-org/sample-repository', 'pullRequest': 55, 'headSha': 'a'*40,
                               'baseSha': 'b'*40, 'model': 'claude-opus-test', 'verdict': 'APPROVED',
                               'blockingFindings': [], 'warnings': [], 'summary': 'backticks ``` are allowed'}}
        self.env['signature'] = base64.b64encode(key.sign(canonical(self.env))).decode()
        self.body = self.encode(self.env)

    @staticmethod
    def encode(value):
        raw = json.dumps(value).encode('utf-8')
        return MARKER + '\n```base64\n' + base64.b64encode(raw).decode() + '\n```'

    def test_parse_backticks(self):
        self.assertEqual(parse_comment(self.body), self.env)

    def test_reject_extra_text(self):
        with self.assertRaises(ValueError):
            parse_comment(self.body + 'more')

    def test_reject_invalid_base64(self):
        with self.assertRaises(ValueError):
            parse_comment(MARKER + '\n```base64\n!!!\n```')

    @patch('local_review_transport.gh')
    def test_valid_event(self, gh):
        event = {'action': 'created', 'repository': {'full_name': 'sample-org/sample-repository'},
                 'issue': {'number': 55, 'pull_request': {}}, 'comment': {'id': 99, 'body': self.body}}
        gh.side_effect = [{'id': 99, 'body': self.body},
                          {'state': 'open', 'base': {'ref': 'main', 'sha': 'b'*40}, 'head': {'sha': 'a'*40}}]
        record, comment_id, nonce = validate_event(event, self.pub)
        self.assertEqual((comment_id, nonce), (99, 'b'*32))
        self.assertEqual(record['verdict'], 'APPROVED')

    def test_bad_signature(self):
        self.env['review']['verdict'] = 'REJECTED'
        event = {'action': 'created', 'repository': {'full_name': 'sample-org/sample-repository'},
                 'issue': {'number': 55, 'pull_request': {}},
                 'comment': {'id': 99, 'body': self.encode(self.env)}}
        with self.assertRaises(ValueError):
            validate_event(event, self.pub)


if __name__ == '__main__':
    unittest.main()
