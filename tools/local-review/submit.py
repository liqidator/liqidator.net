#!/usr/bin/env python3
"""Submit signed review as an untrusted PR comment transport; never publishes checks."""
import argparse
import json
import subprocess
from pathlib import Path

MARKER = '<!-- trusted-local-opus-review:v1 -->'


def submit(path):
    envelope = json.loads(Path(path).read_text(encoding='utf-8'))
    record = envelope['review']
    payload = json.dumps(envelope, sort_keys=True, separators=(',', ':'))
    if len(payload.encode('utf-8')) > 24000:
        raise ValueError('Envelope too large')
    body = MARKER + '\n```json\n' + payload + '\n```'
    subprocess.run(['gh', 'api', '--method', 'POST', f"repos/{record['repository']}/issues/{record['pullRequest']}/comments", '-f', f'body={body}'], check=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--envelope', required=True)
    submit(parser.parse_args().envelope)
