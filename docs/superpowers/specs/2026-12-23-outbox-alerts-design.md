# Alerts for messages that are not delivered: design

Status: approved, 2026-12-23. Decisions: TECHNOLOGY-021, -023, -025, -026; ARCHITECTURE-012, -015.
"(My call)" marks a choice made while writing.

## 1. Intent
A person learns within minutes that messages between BCs are not arriving, without watching the log. Today the only sign is a warning there.

**Goals:** an alert for each way a message can fail to arrive; an alert when the watching itself stops; no personal data leaves the core.

**Non-goals:** dashboards, tracing, log collection, health probes, metrics of the BFF, an automatic retry of failed messages, delivery reports of the mail provider.

**It has failed if** registration emails stop for an hour and nobody is told, or if alerts come so often that they are ignored.

## 2. What an alert on failed messages would miss
TECHNOLOGY-023 asks for two numbers: failed messages and the age of the oldest undelivered one. The only message we have today shows that the first is not enough:

| What goes wrong | What happens to the message | Failed messages | Oldest message |
|---|---|---|---|
| A bug, or a cause that lasts longer than about 2 hours | `FAILED`, stays | **seen** | seen |
| Mail server down or wrong password | retried until the code expires after 15 minutes, then **done without an email** | never seen | **seen, but only until then** |
| Mail server rejects every address, for example because our account is blocked | **done without an email**, at the first attempt | never seen | never seen |
| Core down, or its database unreachable | waits | not measured | not measured |
| Old version running that does not know the message | waits, polling pauses | never seen | **seen** |

So the age must raise an alert well before 15 minutes, emails that were given up must be counted, and missing measurements must raise an alert too.

## 3. Approaches
| | Approach | Trade-off | |
|---|---|---|---|
| A | The core offers its numbers at an HTTP endpoint and Prometheus fetches them | the usual way, but the core has no web server today; it would get one, plus an unauthenticated or separately secured port (ARCHITECTURE-012) | rejected |
| **B** | **The core sends its numbers by OTLP to a metrics server, which holds the rules and sends the alerts** | needs a metrics server when deployed; no new port, no provider in our code, and it notices when the core is silent | **proposed** |
| C | The core sends an alert itself, by email or webhook | no extra server, but a dead core reports nothing, and with email the alert would take the same broken path; we would write the repetition and grouping | rejected |
| D | A scheduled job queries the outbox table | small, but sees neither emails that were given up nor its own failure, and needs one more database access | rejected |

## 4. How it works
```mermaid
flowchart LR
    DB[(schema outbox)] -->|every 15 s| NM[Namastack observability module]
    N[Notifications] -->|email given up| M
    NM --> M[Micrometer]
    M -->|OTLP over HTTPS, every 30 s| P[metrics server with our rules]
    P --> A[person on duty]
```
- **Outbox numbers** come from Namastack's own module `namastack-outbox-observability`, in the same version as the rest. It also brings Spring Boot's tracing library; no tracer is configured, so nothing is traced. No code of ours reads the table.
- **Given-up emails** are counted by Notifications: `liqidator.notifications.email.given.up` with the reason `expired` or `rejected`. Both series exist from the start with the value 0, otherwise the first event would not be seen as an increase.
- **Sending** is Micrometer's OTLP registry, set up by Spring Boot. It works without a web server, because the core opens the connection.
- **Where it goes in the code (my call):** the Namastack module belongs to `liqidator-outbox-spring-boot-starter`, the OTLP registry to `core-app`. There is no new starter, because it would only wrap what Spring Boot already configures.

**Only what an alert uses is sent.** All other metrics are switched off by configuration. Labels hold status, reason and instance, never an address, user id, message key or error text.

## 5. The alerts
Rules are a Prometheus rule file in the repository, `infra/monitoring/outbox-alerts.yml`, because the number they watch and the code that produces it change together. All thresholds are my call.

| Alert | Fires when | Urgency | Why this value |
|---|---|---|---|
| `OutboxMessageFailed` | a failed message exists, for 1 minute | today | it stays until a person acts and holds back others |
| `OutboxDeliveryDelayed` | the oldest waiting message is older than 5 minutes | now | normal delivery takes seconds; 10 of the code's 15 minutes are left |
| `EmailsExpired` | an email was given up as `expired` in the last hour | today | a person did not get their code |
| `EmailsRejected` | 5 or more were `rejected` in the last hour | today | single typing errors are normal, a series is our problem |
| `OutboxNotMeasured` | no successful measurement for 5 minutes, or no data at all | now | core, database or connection down; without it silence would look healthy |

Each alert links to the matching part of `docs/outbox-operations.md`. That guide gets a section per alert: what it means, what to check first, what to do.

With several instances, each one measures only its share of the waiting messages, so the rules take the highest value. Each instance therefore sends a name of its own.

A message held back behind a `FAILED` one also grows old, so both alerts fire. That is right: the second one says that more is affected.

## 6. When parts fail
| Failure | Effect | Covered by |
|---|---|---|
| Metrics server unreachable | messages are still delivered, the core logs a warning, numbers of that time are lost | `OutboxNotMeasured`, once the server is back or if only the connection is broken |
| Database unreachable | the numbers become empty instead of staying at the last value | `OutboxNotMeasured` |
| Core restarts | counters start again at 0, which the rules allow for | |
| **Metrics server itself down** | **no alerts at all** | nothing in this repository; a hosted service watches itself, an own one needs a second watcher |

## 7. Configuration and security
- Address and access token of the metrics server come from the environment and have no default (TECHNOLOGY-021), so a deployment without monitoring does not start. The token is a secret.
- HTTPS in every deployed environment.
- The `local` profile sends nothing, so nobody needs a metrics server to develop.

## 8. Tests
- **Core with PostgreSQL and a real Prometheus container:** a message that fails for good, one that waits, and both kinds of given-up email arrive under the names the rules use. This is the test that notices when a Namastack upgrade renames a metric.
- **Nothing else is sent:** the list of arriving metrics and labels is compared with a committed one.
- **Rules:** Prometheus' own test tool runs them against made-up histories in every build: each alert fires when it should, and none does in normal operation, during a restart or for one mistyped address.
- **Unreachable metrics server:** the core starts and still delivers.

## 9. Decisions this needs
| Document | Change |
|---|---|
| New **TECHNOLOGY-026: Metrics and alerts** | metrics leave the core by OTLP only; rules in Prometheus format in this repository; only what an alert uses; no personal data; no new port |
| **TECHNOLOGY-023**, "Monitoring" | adds the given-up emails and the missing measurement to the two numbers |

**Decided later, before the first deployment** (goes to `docs/open-questions.md`): which metrics server, and who is told and how. The code and rules do not depend on it, as long as the server accepts OTLP and runs Prometheus rules. One condition is fixed now: **alerts must not go through the mail provider that sends our own emails.**

## 10. Order of work
1. ADRs.
2. Core: Namastack module, OTLP registry, list of allowed metrics, counter in Notifications, tests with Prometheus.
3. Rules with their tests in the build, operator guide, gaps list.

Two pull requests: 1 alone, then 2 and 3 together, because rules without numbers prove nothing.

## 11. Not proven yet
Read in the source or documentation, but not run; the first test in step 2 settles each:
- that Namastack's module works with our replaced database beans and the `outbox` role's rights;
- that Spring Boot sends OTLP metrics from an application without a web server;
- how empty values and metric names arrive in Prometheus.

If the first fails, we fall back to a small query of our own in the starter. The rest of the design stays.
