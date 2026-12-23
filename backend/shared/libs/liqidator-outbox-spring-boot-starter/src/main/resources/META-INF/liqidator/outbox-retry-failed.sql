-- Delivers a failed message again. Fix the cause first. Run with the outbox role: psql -v id=<id> -f outbox-retry-failed.sql
UPDATE outbox.outbox_record
SET status = 'NEW', failure_count = 0, next_retry_at = now()
WHERE id = :'id' AND status = 'FAILED';
