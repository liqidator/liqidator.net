import base64
import sys
import time
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from cryptography.hazmat.primitives import serialization
from hybrid_review import canonical, verify_envelope

class HybridReviewTests(unittest.TestCase):
    def setUp(self):
        self.key = Ed25519PrivateKey.generate()
        self.public = base64.b64encode(self.key.public_key().public_bytes(encoding=serialization.Encoding.Raw, format=serialization.PublicFormat.Raw)).decode()
        now = int(time.time())
        self.envelope = {'schemaVersion': 1, 'provider': 'local', 'issuedAt': now, 'expiresAt': now + 300, 'nonce': 'a' * 32,
            'review': {'repository': 'sample-org/sample-repository', 'pullRequest': 55, 'headSha': 'a' * 40, 'baseSha': 'b' * 40,
                       'model': 'claude-opus-test', 'verdict': 'APPROVED', 'blockingFindings': [], 'warnings': [], 'summary': 'ok'}}
        self.sign()

    def sign(self):
        self.envelope['signature'] = base64.b64encode(self.key.sign(canonical({k: v for k, v in self.envelope.items() if k != 'signature'}))).decode()

    def test_valid(self):
        self.assertEqual(verify_envelope(self.envelope, self.public)['verdict'], 'APPROVED')

    def test_tamper(self):
        self.envelope['review']['verdict'] = 'REJECTED'
        with self.assertRaises(ValueError): verify_envelope(self.envelope, self.public)

    def test_expired(self):
        with self.assertRaises(ValueError): verify_envelope(self.envelope, self.public, now=self.envelope['expiresAt'])

    def test_unknown_key(self):
        other = Ed25519PrivateKey.generate()
        pub = base64.b64encode(other.public_key().public_bytes(encoding=serialization.Encoding.Raw, format=serialization.PublicFormat.Raw)).decode()
        with self.assertRaises(ValueError): verify_envelope(self.envelope, pub)

    def test_unexpected_field(self):
        self.envelope['unexpected'] = True
        with self.assertRaises(ValueError): verify_envelope(self.envelope, self.public)

if __name__ == '__main__': unittest.main()
