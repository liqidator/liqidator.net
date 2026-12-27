-- Gives a failed message up for good and releases the later ones with its key. Run with the outbox role:
-- psql -v id=<id> -f outbox-skip-failed.sql
DELETE FROM outbox.outbox_record
WHERE id = :'id' AND status = 'FAILED';
