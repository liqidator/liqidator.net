# ARCHITECTURE-016: Idempotency keys for BFF actions

**Status:** Accepted  
**Date:** 2026-12-22  
**Related:** ARCHITECTURE-002, -012, -014, -015; TECHNOLOGY-006, -008, -014, -016, -023; BUSINESS/IDENTITY-005, BUSINESS/USERS-004  

## Context
ARCHITECTURE-014 now allows an `Idempotency-Key` header on selected actions. Something has to remember the keys. The BFF has no database and owns no domain state (ARCHITECTURE-002). A key stored apart from the business change could also be saved without the change, or the change without the key.

## Decision
The BFF checks and forwards the key. The BC that executes the operation stores it, in its own schema and in the same local transaction as the business change.

## Rules and responsibilities
**When.** An action gets a key only if repeating it does harm and nothing else prevents it. In this order:
1. The operation is naturally idempotent (deleting a user): no key.
2. The request already carries an id with a business meaning that the BC keeps unique (an invoice number): no key.
3. Otherwise: the action requires `Idempotency-Key`. An id invented only to detect repetition is an idempotency key and is not modelled as a business field.

A key never replaces a business invariant. A rule such as "one order per cart" stays a constraint of the BC.

**BFF.** Rejects a missing or malformed key before calling the core. Forwards the key as the field `idempotency_key` of the protobuf request, so it is part of the reviewed contract. Stores nothing.

**BC.** One table per BC schema:

| Column | Meaning |
|---|---|
| `caller`, `operation`, `key` | primary key; the caller is issuer and subject of the validated token, never a value sent by the BFF; for a call from another BC, that BC's name |
| `fingerprint` | SHA-256 over the values of the command, not over protobuf bytes, which are not canonical |
| `result` | what is needed to repeat the answer: ids and status, no personal data |
| `created_at` | start of the retention period |

The code is in `liqidator-idempotency-spring-boot-starter` (ARCHITECTURE-015).

**Flow, in one transaction.**
1. Insert the key with `INSERT ... ON CONFLICT DO NOTHING`.
2. Inserted: run the operation, store the result, commit.
3. Not inserted and the fingerprint matches: return the stored result.
4. Not inserted and the fingerprint differs: reject.

A concurrent request with the same key waits in step 1 until the first transaction ends. No "in progress" row is ever visible, so a crash leaves nothing to clean up. The wait has a limit below the call's deadline.

The native SQL is justified under TECHNOLOGY-016 point 6: a plain insert that violates the constraint aborts the whole PostgreSQL transaction, so the stored result could no longer be read in it.

**Outcomes.**

| Outcome | HTTP | Key stored | Same key again |
|---|---|---|---|
| Completed | 200 `COMPLETED` | yes | same result |
| Durably accepted, work continues | 202 `ACCEPTED` | yes, with the outbox entry (TECHNOLOGY-023) | same result |
| Rejected by a business rule | 4xx with `code` | no, rolled back | evaluated again |
| Same key, different request | 422 `idempotencyKeyReused` | unchanged | 422 |
| First request still running when the wait ends | 409 `requestInProgress` | by the first request | safe to repeat |
| Unknown: timeout or lost answer | 504 or 502 | perhaps | safe to repeat, and the way to find out |

**Limits.** The operation must be a local transaction of one BC. A call to another system inside it is not covered; such work goes through the outbox.

**Retention.** Default 24 hours, configurable (`liqidator.reliability.idempotency.retention`). After that a key counts as new. Expired rows are deleted by a scheduled job. An operation can declare that its keys never expire, when a late repetition would break a business guarantee; this is part of the operation's code, not configuration.

## User registration: `registrationId` is replaced
`registrationId` only detects repetition, so creating a user becomes the first action with an idempotency key.

- **HTTP:** `userSubmitted` requires the header, and `registrationId` leaves the body. This is an intended breaking change of `users-v1.yaml`, with a reviewed oasdiff exception (ARCHITECTURE-014).
- **gRPC:** `CreateUserRequest` gets `idempotency_key`; `registration_id` is marked deprecated and ignored. It is not removed, because `buf` treats that as breaking within `v1`.
- **Module API:** `UsersFacade.register` takes the caller and the key instead of `registrationId`.
- **Keys of this operation never expire.** IDENTITY-005 promises exactly one user per external account. Identity calls Users and stores the link afterwards; if it fails in between and the person returns after days, an expired key would create a second user. Identity therefore saves its key with the pending registration before the call and reuses it.
- **Changed behavior:** the same key with different data was answered with the first user; it is now a 422.
- **Unchanged behavior:** repeating the registration of a user who was deleted since is a 409 (USERS-004). Its code changes from `registrationDeleted` to `userDeleted`.
- **Database:** one migration creates the key table and makes `app_user.registration_id` nullable. A later release drops the column (TECHNOLOGY-006, expand-contract). Old ids are not copied: a form that was submitted before the release and is submitted again after it could create a second user.

## Alternatives
- **Store in the BFF:** needs a database for the BFF, cannot be atomic with the business change, and needs an "in progress" state with recovery after a crash.
- **Redis or another shared store:** a new technology with the same atomicity problem.
- **Business ids only (ARCHITECTURE-014 before this change):** every operation without a natural id invents one, as `registrationId` did, and solves conflicts and results again.
- **gRPC metadata instead of a field:** no change per message, but invisible to the contract and to `buf`.

## Consequences
- Each BC with such an action adds the table in its own migration.
- A key protects one operation in one BC, not a process across several.
- The contract, BFF, web app and Users BC change together for registration.

## Verification
PostgreSQL tests with Testcontainers for each operation with a key: repeated request, concurrent requests, different request with the same key, another caller with the same key, rollback after a rejection, crash before commit, expiry. For registration also: a key older than the retention still returns the first user, and the existing concurrency test keeps passing. BFF tests cover the header and the status codes. Implemented for creating a user; expiry is not built yet (`docs/implementation-gaps.md`).
