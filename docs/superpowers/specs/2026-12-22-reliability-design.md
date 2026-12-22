# Reliability libraries: design

Status: approved, 2026-12-22. Decisions: ARCHITECTURE-014, -015, -016; TECHNOLOGY-011, -014, -023, -024.
The ADRs hold the rules and are not repeated here. This document says how the parts fit together, what is built, and in which order. "(My call)" marks a choice made while writing and approved with this design.

## 1. Intent
Work that crosses a BC boundary, or is repeated because an answer got lost, must neither disappear nor happen twice. Each BC keeps its own data and transactions, and a BC can later move to its own service without rewriting its business code.

**Goals:** durable messages between BCs, safe repetition of dangerous actions, bounded waiting on remote calls, one way to do each of these.

**Non-goals:** exactly-once delivery, a workflow engine, a broker, extraction of a BC (human decision, ARCHITECTURE-003).

**It has failed if** a message can be lost without anyone noticing, if BC code depends on Namastack, or if a mechanism is built that nothing uses.

## 2. Where we are
| Area | Today | Gap |
|---|---|---|
| BFF to core | gRPC with a 5 s deadline, errors mapped to HTTP | none that hurts today |
| Creating a user | safe to repeat through `registrationId` | the id is technical, and different data under the same id is silently ignored |
| Deleting a user | naturally idempotent | none |
| BC to BC | no calls, no events | no durable way to send a message |
| Databases | only Users has a schema, role, pool, transaction manager and Flyway run | Identity and Notifications need theirs before they can consume messages |
| Tracing, metrics | none configured | failures are visible only in logs |
| Modulith 2.2.0 | verifies boundaries in tests only | unchanged |

## 3. Approaches considered
| Approach | Trade-off | |
|---|---|---|
| Modulith event registry with our own store | standard listeners, but we write the store and the backoff | rejected |
| Our own JPA outbox (the pasted specification) | full control, but we own claiming, ordering and coordination | rejected |
| Namastack, one database role for all BCs | no code of ours, but the database no longer separates BCs | rejected |
| **Namastack, one role per BC, writing through the BC's transaction** | about 30 lines of ours, checked at every upgrade | **chosen 2026-12-22, after a spike** |

## 4. Architecture
```mermaid
flowchart LR
    Web[Angular] -->|HTTP, Idempotency-Key| BFF
    BFF -->|gRPC, deadline, key as field| UG[Users gRPC]
    subgraph core-app
        UG --> UA[Users application]
        UA -->|one transaction| UDB[(schema users<br/>data + keys)]
        UA -->|same transaction| ODB[(schema outbox)]
        ODB -->|Namastack polling| NM[Notifications messaging adapter]
        NM -->|one transaction| NDB[(schema notifications<br/>inbox + data)]
    end
```
Notifications stands for any consumer; no message is decided yet (Section 18, phase 3).

**Outcomes of a command**

| Outcome | gRPC | HTTP |
|---|---|---|
| COMPLETED | OK | 200 `COMPLETED` |
| ACCEPTED: the intent and its outbox message are committed | OK, stated in the contract | 202 `ACCEPTED` |
| REJECTED | `INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION` | 400, 404, 409 with `code` |
| Key reused for a different request | `ALREADY_EXISTS` | 422 `idempotencyKeyReused` |
| First request still running | `ABORTED` | 409 `requestInProgress` |
| UNKNOWN | `DEADLINE_EXCEEDED`, `UNAVAILABLE` | 504, 502 |

The gRPC codes for the two key errors are my call. UNKNOWN is never reported as a failure of the operation: it may have succeeded.

## 5. Modules and packages
`backend/shared/libs/`, one Gradle project per starter (ARCHITECTURE-015):

| Starter | Packages under `net.liqidator.app.shared` | Used by |
|---|---|---|
| `liqidator-idempotency-spring-boot-starter` | `idempotency`, `idempotency.autoconfigure` | BCs, core-app |
| `liqidator-messaging-spring-boot-starter` | `messaging` (JDK only), `messaging.autoconfigure` | BCs including `api`, core-app |
| `liqidator-outbox-spring-boot-starter` | `outbox`, `outbox.autoconfigure`; depends on messaging and Namastack | core-app; BCs for `Inbox` and the handler annotation |
| `liqidator-resilience-spring-boot-starter` | `resilience`, `resilience.autoconfigure` | BFF and BCs with remote calls |

A BC sees Namastack's `@OutboxHandler` and `OutboxRecordMetadata` only in `infrastructure.messaging`. An ArchUnit rule forbids `io.namastack..` elsewhere in a BC.

## 6. Public interfaces
Signatures show the intent; the plan may refine them.

```java
// messaging: plain Java
public record MessageMetadata(UUID messageId, UUID correlationId, UUID causationId, Instant occurredAt) {}

public interface Message {
    MessageMetadata metadata();
}

/** Creates metadata: a new process, or the consequence of a received message. */
public interface MessageMetadataFactory {
    MessageMetadata start();
    MessageMetadata causedBy(MessageMetadata cause); // same correlationId, causationId = cause.messageId
}

/** Saves a message in the caller's open BC transaction. Fails without one. Delivery is asynchronous, at least once. */
public interface MessagePublisher {
    void publish(Message message, String orderingKey);
}
```
```java
// outbox: one bean per consuming BC
public interface Inbox {
    /** Runs the work once per consumer and message, in one transaction of this BC. Returns false for a duplicate. */
    boolean processOnce(String consumerId, UUID messageId, Runnable work);
}
```
```java
// idempotency: one bean per BC
public interface IdempotentOperations {
    /**
     * Runs the operation once per caller, operation name and key, and returns the stored result on repetition.
     * @throws IdempotencyKeyReusedException if the key was used with a different fingerprint
     * @throws RequestInProgressException if the first request is still running when the wait limit is reached
     */
    <T> T execute(IdempotentRequest request, Class<T> resultType, Supplier<T> operation);
}
public record IdempotentRequest(String caller, String operation, UUID key, String fingerprint, Expiry expiry) {
    public enum Expiry { AFTER_RETENTION, NEVER }
}
```
A consumer, as an example:
```java
@Component
class UserRegisteredHandler { // notifications.infrastructure.messaging
    @OutboxHandler(id = "notifications.user-registered", processingGroup = "notifications")
    void on(UserRegisteredV1 event) {
        inbox.processOnce("notifications.user-registered", event.metadata().messageId(),
            () -> notifications.welcome(event.userId()));
    }
}
```

**What a BC declares.** Its persistence configuration in the core app adds one bean per mechanism it uses, naming data source, transaction manager and schema, for example `usersIdempotentOperations`. The outbox starter collects a `PublishingBc(name, dataSource)` bean from each publisher. Nothing is found by scanning.

## 7. Idempotency
Table in each BC that needs it, created by its own migration:
```sql
CREATE TABLE idempotency_key (
    caller      varchar(512) NOT NULL,
    operation   varchar(100) NOT NULL,
    key         uuid         NOT NULL,
    fingerprint char(64)     NOT NULL,
    result      text,
    created_at  timestamptz  NOT NULL,
    expires_at  timestamptz,           -- NULL: never expires
    PRIMARY KEY (caller, operation, key)
);
```
**First version.** Expiry (`expires_at`, `retention`, `Expiry`, the cleanup job) is built with the first operation whose keys expire; registration keys never do. `execute` takes and returns the result as a `String`, because the only result is an id.

The flow is in ARCHITECTURE-016. Details that are easy to get wrong:
- **Waiting:** a second request waits inside `INSERT ... ON CONFLICT DO NOTHING`. The wait is limited by `lock_timeout`, set for this statement only and then restored, so business statements keep their own limits. When it is reached, the transaction ends and the caller gets `RequestInProgressException`.
- **Isolation:** the design relies on PostgreSQL's default `READ COMMITTED`, where the following `SELECT` sees the row the first transaction just committed.
- **Expired key:** a repeated key past its expiry is deleted and inserted again in the same transaction, so correctness does not depend on the cleanup job.
- **Fingerprint:** SHA-256 over the operation's values in a fixed order, each with its length, so that `("ab","c")` and `("a","bc")` differ.
- **Rejections** roll back and are not stored.

**Registration** is the first user. Changes, together in one pull request:
1. Migration `V3`: create `idempotency_key`, make `app_user.registration_id` nullable. A later release drops the column.
2. `UsersFacade.register(caller, idempotencyKey, email, firstName, lastName)`; expiry `NEVER`.
3. `users.proto`: add `idempotency_key`, deprecate `registration_id`. `UsersGrpcService` takes the caller from the validated token.
4. `users-v1.yaml`: required header on `userSubmitted`, `registrationId` removed, 422 and the 409 codes; reviewed oasdiff exception.
5. BFF: header validation, forwarding, new error mapping.
6. Web app: sends the header. It already keeps the id for an unchanged form and renews it when a field changes.

Core and BFF must be deployed together: an old BFF sends no key and would get a 400. This is acceptable because no deployed environment exists.

## 8. Outbox
- **Connection:** two beans replace Namastack's `outboxJdbcTemplate` and `outboxTransactionTemplate`. With one open BC transaction they use its connection; with none they use the outbox role's pool; with two they fail.
- **Publishing** checks that the open transaction belongs to a registered BC. Namastack itself only checks that some transaction is open.
- **Groups:** `namastack.outbox.processing-groups.enabled=true` from the first release, because switching later requires draining the outbox.
- **Retry:** the first after 2 s, doubling up to 10 minutes, with jitter, 20 retries. That is a little over two hours, long enough for a restart or a short outage. (My call)
- **Cleanup:** completed messages are deleted at once. Inbox rows are kept for 30 days. (My call)

**A message that has failed for good.** Namastack leaves it as `FAILED`, and later messages with the same key in the same group wait behind it. It offers deletion but no retry. An operator therefore does one of two things with documented SQL, run with the outbox role after the cause is fixed:
- **Retry:** set the status back to `NEW`, the failure count to 0 and the next attempt to now.
- **Skip:** mark it completed, which releases the messages behind it.

There is no HTTP endpoint for this, because it would need its own authorization. Namastack's actuator endpoint, which deletes messages, is not added.

**A handler or message class that no longer exists.** Namastack leaves the message pending and pauses polling on that instance, which delays every BC. So handler ids and message class names are part of a contract: a test compares them with a committed list, and removing an entry needs a check that nothing undelivered still uses it.

## 9. Inbox
```sql
CREATE TABLE processed_message (
    consumer_id  varchar(200) NOT NULL,
    message_id   uuid         NOT NULL,
    processed_at timestamptz  NOT NULL,
    PRIMARY KEY (consumer_id, message_id)
);
```
`processOnce` opens the BC's transaction, inserts the row and runs the work only if the row is new. If the work fails, the row is rolled back with it, so the redelivery is processed. A business rejection is recorded by the work itself and returns normally.

## 10. Retry and recovery
| Failure | Reaction |
|---|---|
| Transient, message | backoff by the outbox |
| Transient, synchronous call | no automatic retry; the user repeats with the same key |
| Permanent, business | recorded as a result, no retry |
| Permanent, technical (a bug) | `FAILED` after the last attempt, alert, an operator decides |
| Unknown result | repeat with the same key or message id |

**Reconciliation** is not a library feature. When a process across BCs needs it, the owning BC finds its unfinished work and sends the message again, as Identity does with a pending registration.

## 11. Circuit breaker and other limits
TECHNOLOGY-024 decides these. In short: a timeout on every remote call, everything else off. The resilience starter is built with the first external call and offers, per named integration, a retry policy and an optional Resilience4j breaker. Bulkheads and rate limiters get no settings until an integration needs one.

An open breaker throws inside a message handler like any technical failure, so the message stays in the outbox.

## 12. Configuration
| Key | Default | Meaning |
|---|---|---|
| `liqidator.reliability.idempotency.enabled` | `true` | |
| `liqidator.reliability.idempotency.retention` | `24h` | for operations whose keys expire |
| `liqidator.reliability.idempotency.wait-limit` | `2s` | must be shorter than the BFF's deadline (5 s) |
| `liqidator.reliability.outbox.datasource.jdbc-url`, `.username`, `.password` | none, required | the outbox role; the password is a secret |
| `liqidator.reliability.inbox.enabled` | `true` | |
| `liqidator.reliability.inbox.retention` | `30d` | must be longer than all retries together |
| `namastack.outbox.*` | set and explained in `application.yml` | polling, retry, groups, schema name |

Retry and circuit breaker keys arrive with the resilience starter. Environments differ only in variables, as TECHNOLOGY-021 requires; `test` and `uat` get no profiles.

**What "disabled" means.** A mechanism that is switched off while something needs it stops the startup. It never runs with a weaker guarantee.

| Startup fails when | |
|---|---|
| idempotency is off | and a BC declares `IdempotentOperations` |
| the outbox is off | and a handler or a `PublishingBc` exists |
| the inbox is off | and a BC declares an `Inbox` |
| a table or grant is missing | checked with the role that will use it |
| inbox retention is not longer than the total retry time | |
| a handler has no explicit id or group | |

The core cannot see the BFF's deadline, so the relation to `wait-limit` is documented on both properties and not checked.

## 13. Message contracts
The rules are in TECHNOLOGY-023: metadata as a component, version in the class name, new class for a breaking change. The format is JSON through Jackson, readable by a later Kafka consumer. Java class names are stored internally; a broker message would carry a neutral type name such as `users.user-registered.v1`, decided with the Kafka ADR.

Compatibility is tested with committed JSON samples per message version: today's class must still read every sample.

## 14. Correlation and tracing
| Identifier | Lives in | Created by |
|---|---|---|
| Idempotency key | HTTP header, protobuf field, key table | client |
| Message id | `MessageMetadata` | publisher |
| Correlation id | `MessageMetadata`, log field `correlationId` | first message of a process |
| Causation id | `MessageMetadata` | message that caused another |
| Trace and span id | W3C `traceparent`, logs | tracing library |

Correlation comes with the messaging starter. **Tracing is a later phase with its own ADR:** Micrometer Tracing with OpenTelemetry through Spring Boot, and Namastack's observability module for metrics and trace context. For messages, a new trace with a span link to the publisher fits better than one long trace, because retries can happen hours later. Whether Namastack's module can do that is not checked yet.

## 15. Extraction of a BC
Business code uses facades, `MessagePublisher` and message records. These stay; the adapters change.

| | Java call in the core | gRPC | Outbox in the core | Outbox and Kafka |
|---|---|---|---|---|
| Completion | known on return | known, unless the answer is lost | later | later |
| Failure | exception | status, or unknown | retry, then `FAILED` | retry per consumer |
| Timeout | none | required | none for the publisher | none for the publisher |
| Retry | not needed | only if safe to repeat | automatic | automatic |
| Order | call order | none | per key and group | per partition key |
| Delivery | once | zero, one or several times | at least once | at least once |

A Java call therefore cannot simply be swapped for gRPC: the caller must then handle a timeout and an unknown result. Calls between BCs that change data should be safe to repeat from the start, as `register` is.

Steps, after a human decision: own database with the BC's schemas and its own outbox; gRPC for its facade; a broker for its messages; run both paths until the old outbox is empty.

## 16. Failure modes
| What happens | Effect | Protection |
|---|---|---|
| Crash before commit | nothing saved | change and message roll back together |
| Crash after commit, before delivery | message waits | polling after restart |
| Crash after the consumer's commit, before completion | delivered again | inbox |
| Two instances, one message | normally one call | partitions; the inbox if they overlap |
| Consumer keeps failing | its key waits in that BC only | group per BC, `FAILED`, alert, operator |
| Handler or class renamed | that instance pauses for all BCs | contract list test |
| Answer to the BFF lost | outcome unknown | same key |
| Double click, concurrent request | second waits, then gets the first result | primary key |
| Publishing in another BC's transaction | would not be atomic | fails |
| Outbox role or schema unavailable | delivery stops, business changes that publish fail | alert on the oldest message |
| Namastack upgrade changes the two beans | messages no longer atomic | rollback test in every build |

## 17. Tests
PostgreSQL with Testcontainers and one role per BC. The starters are tested with two small BCs that exist only in their test code.

| # | Scenario | How |
|---|---|---|
| 1, 2 | Crash after commit, crash before publication | separate process, killed; a second one delivers |
| 3, 4 | Duplicate, concurrent duplicate | `processOnce` twice, and from 20 threads |
| 5 | Crash before acknowledgement | handler fails after its commit |
| 6 | Transient failure | fails twice, then succeeds |
| 7 | Business rejection | one call, no retry |
| 8 | Open breaker | message stays; with the resilience starter |
| 9 | Restart | committed message, new context |
| 10 | Versions | committed JSON samples |
| 11 | Correlation | chain of two messages |
| 12 | Same key, other payload | facade, gRPC and HTTP (422) |
| 13, 14 | Disabled and unsafe settings | `ApplicationContextRunner`, one case per row in Section 12 |
| 15 | No transaction over two BCs | publishing fails; roles cannot reach each other's tables |
| 16 | Order and groups | a failing BC does not hold back another |
| 17 | Operator SQL | retry and skip, as documented |

The killed process (1, 2) is one test with one JVM start, to keep the build fast.

## 18. Phases
Each phase is one or more pull requests that leave the build green.

| Phase | Content | Starts |
|---|---|---|
| **1. Shared area** (MVP) | move `users-v1` to `backend/shared/contracts`, new graph and package rules | now |
| **2. Idempotency** (MVP) | idempotency starter, registration changed as in Section 7 | after 1 |
| **3. Messages** | messaging and outbox starters, `outbox` role and schema, inbox, first real message | when the first message is decided |
| 4. Observability | ADR, metrics, tracing, alerts | before the first deployment with messages |
| 5. Resilience | resilience starter | with the first external call |
| 6. Broker, extraction | ADR for Kafka | human decision |

Phase 3 waits because no BC has a message to send: IDENTITY-005 calls Users directly, and how the verification email is sent is still open (`docs/open-questions.md`). Building it earlier would be tested only against invented messages.

## 19. ADRs
Accepted: ARCHITECTURE-015, -016; TECHNOLOGY-023, -024.

Needed later: observability (phase 4), broker (phase 6).

Added to TECHNOLOGY-023 with this design, found in Namastack's source after it was accepted: a `FAILED` message holds back later ones of its key until an operator acts, Namastack has no retry for it, and a missing handler pauses delivery for all BCs on that instance.

## 20. Left to the builder
Class names beyond those shown, how the grant check is written, batch sizes, and the schedule of the cleanup job.
