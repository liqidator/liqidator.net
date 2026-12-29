"""Local publisher is intentionally disabled until atomic single-writer design is audited.

The verify-only pilot must never turn an unsigned intermediate artifact into a
trusted check. No check-runs POST or PATCH is permitted here.
"""


def publish_local(payload, repo, number, run_id, app_id):
    raise RuntimeError('Local publisher disabled: atomicity and signed transport release gate unmet')


if __name__ == '__main__':
    raise SystemExit('Local publisher disabled: use verify-only pilot')
