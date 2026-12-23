# First login and email verification: implementation plan

**Goal:** a first login gets exactly one user; without a verified email, the person proves one with an emailed code.
**Design:** `docs/superpowers/specs/2026-12-23-first-login-email-verification-design.md`. Rules: IDENTITY-005, NOTIFICATIONS-001, TECHNOLOGY-023, TECHNOLOGY-025.
**How:** test first, full build in a clean clone, one independent review per pull request. All target `main`; each starts after the previous one is merged. You merge.

## Pull request 0: documents
- Commit the approved design, the ADR changes and this plan (copied to `docs/superpowers/plans/`).

## Pull request 1: first login with a verified email
1. **Check the token.** Log in to the local Keycloak and confirm that the access token has `email`, `email_verified`, `given_name`, `family_name`. If not, add mappers to `realm-liqidator.json`.
2. **Identity's database.** Role and schema in `provision.sql`, password script, `.env.example`, `run.sh`; `IdentityPersistenceConfiguration` like the one for Users, with `logServerErrorDetail=false`. Tables `external_account` and `pending_registration`, without the code columns.
   - Check: Identity's role cannot read `users`, and the reverse.
   - An existing local database needs the new role: document the SQL.
3. **Workflow.** `IdentityFacade.registration(ExternalLogin)` reads the state; `completeLogin(ExternalLogin)` creates or continues. `ExternalLogin` holds issuer, subject, email, emailVerified, firstName, lastName.
   - Check: 20 parallel first logins give one user and one link; an interruption after each step continues; a name changed meanwhile does no harm; two accounts with one email give two users; a deleted user is not recreated.
4. **gRPC.** `identity.proto`, project `:shared:contracts:identity-v1`, `IdentityGrpcService`. The caller comes only from the validated token.
5. **BFF and web app.** `identity-v1.yaml` with the page `registration` and `loginCompleted`; a route guard loads the state after login. A person without a verified email sees "not supported yet".
   - Check: contract tests, web tests, and the existing browser test with the tester registered automatically.

## Pull request 2: outbox, email and code in the backend
6. **Dependencies.** Check advisories for Namastack 2.1.0, Kotlin, the mail starter and Mailpit. Stop and tell you if one is serious.
7. **Messaging starter:** `Message`, `MessageMetadata`, `MessagePublisher`.
8. **Outbox starter:** Namastack writing through the BC's open transaction, explicit processing groups, startup checks; role and schema `outbox` with the insert-only grant.
   - Check: rollback, killed process, restart, two instances, retry, groups, no open transaction, transactions of two BCs, missing table or grant, outbox disabled.
   - Retry and skip of a `FAILED` message as documented SQL, run by a test.
9. **Notifications:** `SendEmailVerificationCodeV1`, handler `notifications.email-verification-code`, template, SMTP with 5-second timeouts, Mailpit in `compose.yaml`.
   - Check: sent, expired, rejected address, temporary failure, timeout; no address or code in the log.
10. **Code in Identity:** a migration adds the code columns; `submitEmail` and `submitCode` with the limits of the design; the hash and the message are saved in one transaction.
    - Check: every limit, also with parallel attempts; new code replaces the old one; SMTP down, then back.
11. **gRPC** for both operations, a stored JSON sample of the message, and the committed list of handler ids and message names.

## Pull request 3: the form
12. **BFF:** `emailSubmitted` (202) and `codeSubmitted`, with the five error codes of the design.
13. **Web app:** form for email and code, "send again", a message for each error, a page for a deleted user.
14. **Browser test:** a second Keycloak user without a verified email; the code is read from Mailpit.
15. **Documents:** gaps, `DOMAIN.md` for Identity and Notifications, operator guide for the outbox.

## Risks
- Pull request 2 is large, because a starter arrives with its first use.
- Namastack is young: its two replaced beans are covered by the rollback test in every build.
- Before a deployment you still need a mail provider and alerts for failed messages.
