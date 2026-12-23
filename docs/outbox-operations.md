# Operating the outbox
Messages between BCs wait in `outbox.outbox_record` until they are delivered, then they are deleted (TECHNOLOGY-023). Work with the role `outbox`. **The rows can hold personal data and codes: do not select `payload` into tickets or logs.**

## Is something stuck?
There are no alerts yet; check the log for `outbox` warnings, or run:

    SELECT id, status, handler_id, failure_count, failure_reason, created_at, next_retry_at
    FROM outbox.outbox_record ORDER BY created_at;

| Seen | Meaning |
|---|---|
| no rows | everything is delivered |
| `NEW`, `failure_count` > 0 | being retried: after 2 s, then doubling up to every 30 s, for about 2 hours |
| `FAILED` | given up. It stays, and holds back later messages with the same key for the same BC |
| old `NEW` rows without a failure | an earlier message with the same key is failing (see above), or no instance delivers. Is the core running? Does the log name an unknown handler or message class (an old version still running)? |

## A failed message
1. Read `failure_reason`, and fix the cause, for example the mail server's address or password.
2. Run one of these scripts from `backend/shared/libs/liqidator-outbox-spring-boot-starter/src/main/resources/META-INF/liqidator/` with the id:

       psql -h <host> -U outbox -d liqidator -v id=<id> -f outbox-retry-failed.sql   # deliver it again
       psql -h <host> -U outbox -d liqidator -v id=<id> -f outbox-skip-failed.sql    # delete it for good

   Without `psql` on your machine, use the local container from the repository root:

       docker compose exec -T postgres psql -U outbox -d liqidator -v id=<id> < <path of the script>

   Each answers `UPDATE 1` or `DELETE 1`; `0` means that no failed message has this id.

A verification code that has expired by then is not sent; retrying it only removes the message.

## Before a deployment
- A message class or handler id is stored with the message. Do not rename, move or remove one while rows with it exist.
- Update Namastack only when its own SQL schema matches our migrations in `db/migration/outbox`.
