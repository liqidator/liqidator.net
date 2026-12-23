# First login and email verification: design

Status: approved, 2026-12-23. Decisions it builds on: BUSINESS/IDENTITY-001, -005, -006; BUSINESS/USERS-002, -004, -005; ARCHITECTURE-014, -015, -016; TECHNOLOGY-014, -023, -024. This is phase 3 of `2026-12-22-reliability-design.md`: the first real message between two BCs.
"(My call)" marks a choice made while writing and approved with this design.

## 1. Intent
A person who logs in for the first time gets exactly one user. If the login brings no verified email, they enter one and prove that it is theirs before the user is created. The email with the code must not get lost when a process crashes or the mail server is down.

**Goals:** the workflow of IDENTITY-005; the outbox with its first real use; email sending owned by Notifications.

**Non-goals:** changing the email of an existing user, linking a second account, login eligibility (IDENTITY-004), other kinds of email, translations, push or SMS.

**It has failed if** one account gets two users, an unverified email reaches Users, an account is matched to a user by email, or a code appears in a log.

## 2. Where we are
- Login works, but nothing happens after it: no link between an account and a user exists.
- Identity and Notifications are empty modules without a database.
- The access token already reaches the core and is validated there. With Keycloak's standard scopes it carries `email`, `email_verified`, `given_name` and `family_name`. **To check first:** that these are in the access token of our realm, not only in the ID token.
- `UsersFacade.register` is safe to repeat with a caller and a key.

## 3. Approaches
| Approach | Trade-off | |
|---|---|---|
| **Identity sends a command to Notifications through the outbox** | needs the messaging and outbox starters; nothing gets lost | **chosen 2026-12-23** |
| Identity sends the email itself | less code, but Identity owns mail delivery and retries | rejected |
| Keycloak verifies the email | least code, but the workflow leaves Identity | rejected |

**Code or link (my call: code).**

| | 6-digit code | Link |
|---|---|---|
| Works when the email is opened on another device | yes | the link opens without a session there |
| Mail scanners that open links | no effect | can use up the link |
| Needs the public address of the app in the core | no | yes |
| Effort for the person | types six digits | one click |

## 4. The workflow
```mermaid
stateDiagram-v2
    [*] --> WAITING_FOR_EMAIL: first login, no verified email
    [*] --> VERIFIED: first login, verified email
    WAITING_FOR_EMAIL --> CODE_SENT: email entered
    CODE_SENT --> CODE_SENT: new code or other email
    CODE_SENT --> VERIFIED: correct code
    WAITING_FOR_EMAIL --> VERIFIED: a later token has a verified email
    CODE_SENT --> VERIFIED: a later token has a verified email
    VERIFIED --> [*]: user created and linked
```
These are the states of a **pending registration**, one per external account (`issuer`, `subject`).

**Creating the user** crosses two BCs and therefore takes three steps:
1. Identity transaction: save the pending registration as `VERIFIED`, with email, names and a generated idempotency key.
2. `UsersFacade.register("identity", key, email, firstName, lastName)`, which has its own transaction in Users.
3. Identity transaction: insert the link and delete the pending registration.

If the process stops after step 1 or 2, the next login continues with step 2 and the same key. It uses the **stored** email and names, not those of the new token. Otherwise a name changed in Keycloak in between would make it a different request, which Users rejects.

**Sending the code** is one Identity transaction: save the hash of the new code and publish the command. The HTTP answer is 202 `ACCEPTED`, the first use of this outcome.

```mermaid
sequenceDiagram
    participant W as Web app
    participant I as Identity
    participant O as outbox
    participant N as Notifications
    participant M as Mail server
    W->>I: email entered
    I->>I: begin, save the hash of the code
    I->>O: insert SendEmailVerificationCodeV1
    I->>I: commit both
    I-->>W: 202 ACCEPTED
    O-->>N: deliver, retry on failure
    N->>M: send
    W->>I: code entered
    I->>I: VERIFIED, then create and link the user
```

## 5. Rules for the code
Domain constants of Identity, not configuration. (My call, all values)

| Rule | Value |
|---|---|
| Form | 6 digits from `SecureRandom` |
| Valid for | 15 minutes, one use; a new code replaces the old one |
| Wrong attempts per code | 5, then a new code is needed |
| Wait before the next code | 60 seconds |
| Codes per account | 5 in 24 hours |

- A code works only in the login session of the account that asked for it, so someone else who reads it cannot use it.
- Guessing: at most 25 tries out of a million in the 24 hours that start with the first code (up to 50 where two such periods meet).
- The limits also bound how much mail one account can send to a stranger's address. Many accounts together are not limited; self-registration in Keycloak is off today.
- The table holds SHA-256 of registration id and code. That keeps the code from casual reading only: six digits can be tried out offline. The short validity and the session are the real protection.
- A wrong attempt is counted and committed before the rejection is returned. Two parallel attempts must not count as one: one atomic update that checks the limit.

## 6. The message
In the `api` package of Notifications, because a command belongs to its receiver (TECHNOLOGY-023):
```java
public record SendEmailVerificationCodeV1(MessageMetadata metadata, String recipient, String code, Instant validUntil)
        implements Message {}
```
- Identity depends on Notifications, never the other way round. An event in Identity's `api` would publish a secret to everyone who listens.
- **It carries personal data and a secret**, although TECHNOLOGY-023 prefers ids. If Notifications asked Identity for them, the two modules would depend on each other. The message is deleted as soon as it is delivered, and the code expires after 15 minutes. `toString()` shows neither.
- Order key and correlation id are the id of the pending registration, so codes for one person arrive in order.

**Notifications** builds the text from its own template and sends it by SMTP.
- **No database and no inbox.** The handler only sends. A mail server cannot take part in our transaction, so an inbox could not prevent a second email after a crash. A second email holds the same code and does no harm.
- An expired message is not sent and counts as done. So an outage longer than 15 minutes never leaves a `FAILED` message that blocks the person's next code. It is logged as a warning, without address or code.
- An address the mail server rejects for good is also done, with a warning. The person sees no email and can enter another address.
- Any other failure is retried by the outbox.

## 7. Starters
As in the reliability design, reduced to what this feature uses:

| Starter | Now | Later, with its first use |
|---|---|---|
| messaging | `Message`, `MessageMetadata`, `MessagePublisher` | metadata "caused by" another message |
| outbox | Namastack, publishing in the BC's transaction, explicit groups, startup checks, operator SQL | **inbox** |

`MessageMetadata.start(correlationId, clock)` creates the metadata; the factory interface of the earlier design is not needed.

Before the dependency is added: Namastack's advisories, and the Kotlin runtime it brings along.

## 8. Data
Identity gets its own role, schema, pool, transaction manager and Flyway run, like Users. The core also gets the role and schema `outbox`. Notifications gets nothing.

| Table in `identity` | Columns |
|---|---|
| `external_account` | `issuer`, `subject` (primary key), `user_id`, `linked_at` |
| `pending_registration` | `id`, `issuer` and `subject` (unique), `idempotency_key`, `email`, `first_name`, `last_name`, `code_hash`, `code_valid_until`, `code_attempts`, `codes_sent`, `codes_counted_since`, `code_sent_at`, `created_at`, `version` |

- Two first logins at the same time: the unique constraint keeps one pending registration, and both continue with its key.
- `user_id` is not unique: IDENTITY-002 allows several accounts per user.
- The upstream account of IDENTITY-006 (Google, Facebook) is not stored yet, because the realm has no such provider. It comes with the first one.

## 9. API
New contract project `identity-v1` with `IdentityService`; the caller always comes from the validated token. Public contract `identity-v1.yaml`, page `registration`:

| Request | Result |
|---|---|
| `GET .../pages/registration` | `state`, and the email to pre-fill the form (the form asks for no names); changes nothing |
| `POST .../actions/loginCompleted` | creates or continues the registration; the user is created here when the token's email is verified |
| `POST .../actions/emailSubmitted` | 202 `ACCEPTED`; also used for "send again" |
| `POST .../actions/codeSubmitted` | 200 `COMPLETED` with navigation |

States for the web app: `NOT_STARTED`, `EMAIL_REQUIRED`, `CODE_SENT`, `COMPLETING`, `REGISTERED`, `USER_DELETED`.
Business errors (409): `codeWrong`, `codeExpired`, `tooManyAttempts`, `resendTooSoon`, `tooManyCodes`.

**No action needs an `Idempotency-Key`** (ARCHITECTURE-016, rule 1). Repeating `loginCompleted` or a correct `codeSubmitted` finds the registration finished and answers the same. Repeating `emailSubmitted` within 60 seconds with the same address sends nothing and answers 202 again; with another address it is `resendTooSoon`.

**Web app:** after login it loads the page state. `NOT_STARTED` and `COMPLETING` send `loginCompleted`; `EMAIL_REQUIRED` and `CODE_SENT` show the form.

## 10. Two deliberate behaviors
- **An unfinished registration does not lock the API. (My call)** The web app leads the person to the form, but the core does not refuse other calls. Today any logged-in account may manage users (AUTHORIZATION-002), with or without a user of its own. Locking belongs to the permission model, which is still open.
- **A deleted user stays deleted. (My call)** If the linked user was deleted, the next login shows that the account was deleted and creates no new user. Otherwise a deletion could be undone by logging in again. Reactivation belongs to IDENTITY-004.

## 11. Email delivery
SMTP through Spring Boot's mail starter, so that any provider works.
- **Timeouts** for connecting, reading and writing: 5 seconds each. JavaMail has none by default. No circuit breaker: the outbox already spaces out the retries.
- **Local:** Mailpit in `compose.yaml` catches all mail and shows it in the browser.
- **Deployed:** the provider, the sender address and its SPF and DKIM records are open, and needed before the first deployment.

| Key | Default |
|---|---|
| `spring.mail.host`, `.port`, `.username`, `.password` | none, required; the password is a secret |
| `liqidator.notifications.email.from` | none, required |
| `liqidator.identity.datasource.*`, `liqidator.reliability.outbox.datasource.*` | none, required, as for Users |

## 12. What can go wrong
| What happens | Result |
|---|---|
| Crash before the commit | no code, no message; the person tries again |
| Crash after the commit | the email is sent after the restart |
| Crash after sending, before completion | the same email twice |
| Mail server down for a few minutes | the email arrives late, still valid |
| Mail server down for longer | no email; the person asks for a new code |
| Crash between creating the user and linking it | the next login continues; one user |
| Two people use the same email | two users, as USERS-002 allows |
| Email typed wrong | enter another one after 60 seconds; the old code no longer works |

## 13. Tests
- **Identity (PostgreSQL):** each transition; 20 parallel first logins give one user and one link; a stop after each of the three steps; changed names in a later token; missing and unverified email; two users with one email; every limit in Section 5, also in parallel; a deleted user.
- **Outbox starter:** the list in TECHNOLOGY-023 without the inbox tests. That includes one role per BC, rollback, a killed process, two instances, groups, unsafe settings and the operator SQL.
- **Notifications:** a real SMTP server in a container; expired message, rejected address, temporary failure, timeout.
- **Contracts:** a stored JSON sample of the message; the list of handler ids and message names; BFF against the OpenAPI contract.
- **Browser:** a second Keycloak test user without a verified email; the code is read from Mailpit.
- No code and no address in any log line or exception.

## 14. Order of work
| Pull request | Content | Useful alone |
|---|---|---|
| 1 | Identity's database; first login with a verified email creates and links the user | yes |
| 2 | messaging and outbox starters, Notifications by SMTP, the code workflow behind gRPC | the backend is complete |
| 3 | `identity-v1.yaml` for the code actions, BFF, web form, browser test | yes |

Pull request 1 brings the page state and `loginCompleted` through BFF and web app. Until pull request 3, a person without a verified email sees that this is not supported yet.
Pull request 2 is large, because a starter arrives with its first use (ARCHITECTURE-015).

## 15. ADRs changed with this design
| ADR | Change |
|---|---|
| IDENTITY-005 | delivery is decided: a code, sent by Notifications; stored data is used when continuing; a deleted user is not recreated |
| NOTIFICATIONS-001 | also accepts commands, not only public events |
| TECHNOLOGY-023 | a consumer that only calls an external system needs no inbox and sends outside a transaction; the inbox is built with its first use |
| **TECHNOLOGY-025, new** | email by SMTP with Spring Boot's mail starter; Mailpit for local use and tests |

In `docs/open-questions.md`, the mail provider and the retention of unfinished registrations replace the entry on email verification.

## 16. Still open
- **Alerts:** failed messages show up only in the log until the observability phase, which is due before the first deployment with messages.
- **Unfinished registrations** hold an email and names and are kept for now. How long is a retention decision, like the one for deleted users.

## 17. Left to the builder
Texts of the email and the form, class names, indexes, polling settings.
