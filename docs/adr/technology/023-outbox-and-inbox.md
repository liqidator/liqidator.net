# TECHNOLOGY-023: Outbox and inbox for messages between BCs

**Status:** Accepted  
**Date:** 2026-12-22  
**Amended:** 2026-12-23: consumers that only call an external system; a build test, not the startup, finds a publishing BC that is not registered; monitoring also covers given-up work and missing measurements (TECHNOLOGY-026).  
**Amends:** TECHNOLOGY-011 (the Modulith event publication registry is not used), TECHNOLOGY-014 (one insert-only grant on the outbox table)  
**Related:** ARCHITECTURE-001, -009, -013, -015; TECHNOLOGY-004, -006, -016, -021  

## Context
A message between BCs must be saved together with the business change that causes it, and delivered even after a crash. TECHNOLOGY-011 chose the Modulith event publication registry for this. The source of Spring Modulith 2.2.0 shows that the registry works with one database connection and one transaction manager. Here each BC has its own role, schema and transaction manager (TECHNOLOGY-014). The registry also has no backoff.

Namastack Outbox 2.1.0 (Apache-2.0, built on Spring Boot 4.2.0) has backoff, order per key and coordination between instances. It also expects one database, but the two beans through which it reaches the database can be replaced.

A throwaway spike on 2026-12-22 ran it with PostgreSQL 18, JPA, two BCs, separate schemas and separate Flyway histories:

| Layout | Result |
|---|---|
| One role for all BCs | works unchanged |
| One role per BC, Namastack on its own connection | broken: after a rollback the message remained |
| One role per BC, Namastack writes through the open transaction of the BC | works |

The first and third layout passed: rollback, retry with backoff, permanent failure, redelivery after a lost acknowledgement, delivery after a restart, and 200 messages on two instances with one handler call each.

## Decision
1. **Outbox:** Namastack Outbox with its JDBC module, wrapped by `liqidator-outbox-spring-boot-starter`.
2. **One technical schema `outbox`** in the same database, with its own role and Flyway history. It holds messages in transit, never business data.
3. **Same transaction:** the starter replaces Namastack's `outboxJdbcTemplate` and `outboxTransactionTemplate`. While a BC's transaction is open, both use that transaction's connection. Otherwise (polling, coordination) they use the outbox role's own connection.
4. **Grant:** each publishing BC role gets `USAGE` on schema `outbox` and `INSERT` on `outbox_record`, and nothing else. It cannot read, change or delete messages.
5. **Inbox:** a consumer records each message in its own schema, in the same transaction as its business change. Namastack has no inbox; the starter provides it.
6. **Guarantee:** at-least-once delivery plus idempotent processing. Never described as exactly-once.

```mermaid
sequenceDiagram
    participant U as Users (role users)
    participant O as outbox schema
    participant N as Notifications (role notifications)
    U->>U: begin, save the user
    U->>O: insert the message (same connection)
    U->>U: commit both
    O-->>N: deliver (polling, outbox role)
    N->>N: begin, insert into the inbox, save the change, commit
    N-->>O: completed
    Note over N,O: crash before "completed": delivered again, the inbox skips it
```

## Rules and responsibilities
**Events and commands.** An event states a completed fact and is named in the past tense. A command asks for behavior and has one receiver. Both are immutable records in the publisher's (event) or receiver's (command) `api` package, never aggregates or JPA entities. `domain.event` stays internal to a BC. An immediate answer still needs a direct call to the module API (ARCHITECTURE-009).

**Layers.** Namastack types stay out of `api`, `domain` and `application`.
- Application code publishes through the interface `MessagePublisher` of the messaging starter, inside its BC's transaction.
- A consumer is an adapter in `infrastructure.messaging`. It opens its BC's transaction, checks the inbox and calls the BC's facade.

**Message metadata.** Every message has a component `MessageMetadata metadata` from `liqidator-messaging-spring-boot-starter`:

| Field | Meaning |
|---|---|
| `messageId` | UUID, created once by the publisher; the same on every redelivery |
| `correlationId` | the business process the message belongs to; not a trace id |
| `causationId` | the message that caused this one, or empty |
| `occurredAt` | from the injected `Clock` |

- Type and major version are part of the class name (`UserRegisteredV1`) and are not repeated as fields. Adding an optional field is compatible. Anything else is a new class, published beside the old one until no consumer needs it.
- A message class is not renamed or moved while undelivered messages exist, because its name is stored.
- Messages carry ids rather than personal data where the consumer can ask for the rest. Where that would make two BCs depend on each other, the message carries the data, and its `toString()` leaves out personal data and secrets.

**Consumers.**
- Every handler has an explicit, stable id. Without one, Namastack derives it from class and method names, and a refactoring would orphan stored messages. An instance that meets a message whose handler or class it does not know pauses its polling, which delays all BCs. A test therefore compares handler ids and message class names with a committed list.
- Namastack stores one record per handler when the message is published. A handler added later does not receive earlier messages, and a message without a handler is not stored. If someone must react to a message, a test proves its handler exists.

**Order.** Messages with the same key, normally the aggregate id, are processed in order. A failing message holds back later ones with that key. Each consuming BC therefore has its own processing group, so that one BC's failure does not hold back another BC. There is no order across keys.

**Inbox.** Table `processed_message` with primary key `(consumer_id, message_id)` in the consumer's schema, created by the consumer's own migration and written with `INSERT ... ON CONFLICT DO NOTHING`. If no row was inserted, the message is skipped. A concurrent duplicate waits for the first transaction. The SQL has the justification given in ARCHITECTURE-016.
- The inbox is not needed when the consumer only calls an operation that is already idempotent.
- A consumer that only calls an external system, such as a mail server, has no inbox. The system cannot join our transaction, so an inbox could not prevent a repeated call after a crash. The call is made outside any database transaction, and the consumer's design states why a repetition does no harm.
- The inbox is built with the first consumer that needs it.
- It detects repeated delivery only. Business uniqueness stays a constraint of the BC.

**Transactions.** Publishing without an open BC transaction fails. So does publishing while transactions of two BCs are open, because the right one would be a guess. No transaction spans two BCs.

**Failures.**
- A technical failure is retried with exponential backoff and jitter.
- After the last attempt the message stays as `FAILED`, raises an alert and waits for a person. It is never deleted automatically. Until then it holds back later messages with the same key in its processing group. Namastack has no retry for it, so an operator retries or skips it with documented SQL.
- A business rejection is a result, not a failure: the consumer records it, publishes an event if someone needs to know, and completes normally.

**Database.** `provision.sql` creates the role and schema `outbox`. The core app owns the migrations of this schema, copied from Namastack's SQL, and they contain the grants. Namastack's schema creation is off.

**Cleanup.** Completed messages are deleted, which also limits how long personal data stays. Inbox rows are kept longer than a message can still be delivered again.

**Configuration.** Namastack's own keys (`namastack.outbox.*`) are set in `application.yml` and documented there, not duplicated. `liqidator.reliability.outbox.*` holds what is ours: the outbox role's connection and the inbox retention. Startup fails when the outbox is disabled while a handler exists or when a table or grant is missing. A BC that publishes without being registered with the starter is found by a test in the build, because the starter cannot know at startup which BC will publish; publishing from it fails.

**Monitoring.** Alerts on the number of failed messages, the age of the oldest undelivered one, work a consumer gave up without a failure, and missing measurements (TECHNOLOGY-026).

**Spring Modulith** keeps checking module boundaries (TECHNOLOGY-004). Its event registry and event externalization are not added.

**Kafka** is not introduced. Namastack has a Kafka module; using it needs its own ADR. An extracted BC (ARCHITECTURE-003) would have its own outbox schema in its own database and would need such a broker.

## Alternatives
- **Modulith registry with our own store per BC:** we would write the store and the backoff inside Modulith's internal model.
- **Our own JPA outbox:** full control, but claiming, ordering and instance coordination would be our code.
- **One role for all BCs:** no code of ours, but the database would no longer keep BCs out of each other's tables.
- **One outbox per BC in one application:** Namastack 2.1.0 ships only the mode with a single outbox.

## Consequences
- A shared technical table that every publishing BC may write to. The database still prevents all access to another BC's data.
- About 30 lines of our own connect Namastack to the BC's transaction. They depend on two bean names, so every Namastack upgrade must pass the tests below before it is merged.
- Namastack is young, changes quickly, appears to depend mainly on one maintainer and does not promise strict semantic versioning. Because its types stay inside the starter and the adapters, it can be replaced; undelivered messages would have to be drained first.
- The Kotlin runtime becomes a dependency of the core app.
- Delivery is by polling, so consumers react with a short delay.

## Verification
Tests with the implementation (Testcontainers, one role per BC as in production):
- everything the spike covered;
- a BC role can insert into `outbox_record` but not read, change or delete it, and cannot reach another BC's schema;
- publishing without a transaction, and with transactions of two BCs open, fails;
- a killed process, concurrent duplicates, a business rejection;
- order per key, and a failing consumer BC does not hold back another;
- an old message version, and passing on of correlation and causation;
- startup with each unsafe configuration.

Not covered by the spike: a killed process, processing groups, load, Kafka. Advisories for Namastack are checked when the dependency is added.
