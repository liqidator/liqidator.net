# Operating the outbox
Messages between BCs wait in `outbox.outbox_record` until they are delivered, then they are deleted (TECHNOLOGY-023). Work with the role `outbox`. **The rows can hold personal data and codes: do not select `payload` into tickets or logs.**

## Is something stuck?
An alert (next section) or this query tells:

    SELECT id, status, handler_id, failure_count, failure_reason, created_at, next_retry_at
    FROM outbox.outbox_record ORDER BY created_at;

| Seen | Meaning |
|---|---|
| no rows | everything is delivered |
| `NEW`, `failure_count` > 0 | being retried: after 2 s, then doubling up to every 30 s, for about 2 hours |
| `FAILED` | given up. It stays, and holds back later messages with the same key for the same BC |
| old `NEW` rows without a failure | an earlier message with the same key is failing (see above), or no instance delivers. Is the core running? Does the log name an unknown handler or message class (an old version still running)? |

## The alerts
The rules are in `infra/monitoring/outbox-alerts.yml` (TECHNOLOGY-026). They reach a person only once a metrics server runs them. `now` means look at it at once, `today` within the working day.

### OutboxMessageFailed
Today. A message was given up after about 2 hours and holds back later ones with its key. Go to "A failed message".

### OutboxDeliveryDelayed
Now. A message has waited for more than 5 minutes; normal is a few seconds. Run the query above.
- It has a `failure_reason`: fix that cause. For `notifications.email-verification-code` it is usually the mail server: down, or a wrong password.
- It has none: an earlier message with its key failed, or the core's log names an unknown handler or message class.

**If this alert ends by itself, that is not always good:** after 15 minutes a verification code expires and its message is removed without an email. `EmailsExpired` then follows.

### EmailsExpired
Today. In the last hour at least one person did not get their code in time. They can ask for a new one on the registration page, so only the cause needs fixing: see `OutboxDeliveryDelayed`. Retrying an old failed message by hand also ends here. The log has a warning per email, without the address.

### EmailsRejected
Today. In the last hour the mail server refused at least 5 addresses for good. The log shows its answer code. One or two are typing errors; a series usually means that the server refuses us, for example a blocked account or a sender address that is not allowed. Look into the mail provider's console. These emails are not sent again; the persons must ask for a new code.

### OutboxNotMeasured
Now. For 5 minutes, or since a start more than a minute ago, nobody has been able to tell whether messages are delivered. Check in this order: does the core run, does it reach its database, does it reach the metrics server (warning `Failed to publish metrics` in its log), is `LIQIDATOR_METRICS_AUTHORIZATION` still valid?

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
- An upgrade may rename a metric; then `MetricsTest` fails, and the rules must change with it.
- The core needs `LIQIDATOR_METRICS_URL` and `LIQIDATOR_METRICS_AUTHORIZATION`, documented in its `application.yml`. The metrics server must accept OTLP, turn names into Prometheus style (`outbox_records`), and run the rule file.
