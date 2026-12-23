# Alerts for messages that are not delivered: implementation plan

**Goal:** a person is alerted within minutes when messages between BCs do not arrive, or when nobody can tell any more.
**Design:** `docs/superpowers/specs/2026-12-23-outbox-alerts-design.md`. Rules: TECHNOLOGY-026, TECHNOLOGY-023, TECHNOLOGY-021.
**How:** test first, full build in a clean clone, one independent review of pull request 2. Both target `main`; the second starts after the first is merged. You merge.

## Pull request 1: documents
- Commit the approved design, TECHNOLOGY-026, the change to TECHNOLOGY-023, the open question and this plan (copied to `docs/superpowers/plans/`).

## Pull request 2: metrics, rules and guide
1. **Dependencies.** Check versions and advisories of `namastack-outbox-observability` 2.1.0, `micrometer-registry-otlp`, Spring Boot's metrics module and the Prometheus image. Stop and tell you if one is serious.
2. **Prove the open points first.** A test starts the core with PostgreSQL and a real Prometheus: do Namastack's numbers arrive, with our replaced database beans, the `outbox` role and no web server?
   - If Namastack's module does not work with our setup: a small query in the outbox starter instead. If OTLP without a web server does not work: stop and ask you, because that changes TECHNOLOGY-026.
3. **Outbox starter and core:** add the libraries; send every 30 seconds; switch off all metrics except those the rules use; an own name per instance.
   - Check: the arriving metric names and labels equal a committed list; no address, key or user id; the core still opens no new port and no new gRPC service.
4. **Notifications:** counter `liqidator.notifications.email.given.up` with reason `expired` or `rejected`, present with 0 from the start.
   - Check: each reason is counted once; a temporary failure is not counted.
5. **Configuration:** address and token from `LIQIDATOR_*` variables without a default; the `local` profile sends nothing. `run.sh` and `.env` stay as they are.
   - Check: a missing address stops the start; with an unreachable metrics server the core starts and still delivers a message.
6. **Rules** in `infra/monitoring/outbox-alerts.yml`: `OutboxMessageFailed`, `OutboxDeliveryDelayed` (5 minutes), `EmailsExpired`, `EmailsRejected` (5 per hour), `OutboxNotMeasured` (5 minutes).
   - Check: a new task `verifyAlertRules` in `build` runs Prometheus' own test tool: each alert fires when it should; none in normal operation, during a restart, or for one mistyped address; two instances; no data at all.
   - Check: every metric in the rules is in the list of step 3.
7. **Documents:** a section per alert in `docs/outbox-operations.md`, which every alert links to; `docs/implementation-gaps.md`; `DOMAIN.md` of Notifications.

## Risks
- Namastack may rename a metric in an upgrade; the test of step 3 finds it.
- The thresholds are estimates until there is real traffic.
- Until you choose a metrics server and who is alerted, the alerts exist but reach nobody. That is needed before the first deployment.
