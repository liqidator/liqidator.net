# BUSINESS/IDENTITY-005: Identity: first-login registration workflow

**Status:** Accepted  
**Date:** 2026-12-13  
**Amended:** 2026-12-23: the email is verified with a code sent by Notifications; behavior after an interruption and for a deleted user is decided.  
**Amended:** 2026-12-26: people can register themselves at the identity provider; the date of birth is taken over.

## Context
A first login with an external provider must create a user and link the external account (IDENTITY-001). Email is mandatory (USERS-002), but providers may return no email or an unverified one.

## Decision
Identity owns the workflow. On an authenticated request whose external account is not linked, Identity takes the profile claims, calls the Users public API to create the user, and stores the link (IDENTITY-006). If the token carries no email or `email_verified` is not true, registration stays pending: the user must enter an email and verify it before the user is created.

The email is verified with a 6-digit code. Identity creates the code and asks Notifications to send it, with a command through the outbox (TECHNOLOGY-023). The code is valid for 15 minutes and for one use, and only in the login session of the account that requested it. Limits: 5 wrong attempts per code, 60 seconds between codes, 5 codes per account in 24 hours.

**Self-registration.** People register at the identity provider, never in the BFF or the web app. The form asks for email, first name, last name and date of birth, all required.
- The email must be verified with a link before a password or passkey can be set and before any login. The provider sends this link and the recovery link itself (TECHNOLOGY-025). The 6-digit code above remains for a login without a verified email.
- An account has a password, one or more passkeys, or both. At least one is always required, and neither is preferred. The last one cannot be removed.
- An email belongs to at most one account at the provider. This is a rule for logging in, not for the profile: Users still allows the same email for several users (USERS-002), and nothing is linked by email.
- Registration and recovery answer the same way, and in the same time, whether or not the email has an account. The owner of an existing account is told by email.
- After the link is opened, the person confirms or corrects names and date of birth before the account is finished: whoever filled in the form had not yet proven the email. A second registration with the same email never invalidates the first link.
- Recovery needs access to the mailbox, asks for a new password or passkey, and ends all other sessions at the provider; a session of the app follows when its access token has to be refreshed. An old password that was not replaced is removed. It never forces a password on a person who uses passkeys.
- Until permissions exist (AUTHORIZATION-002), self-registration is switched on only in the local environment.

## Rules and responsibilities
Identity may depend on the Users public API; Users must never depend on Identity. Never match or link an existing user by email. The workflow is idempotent per external account: concurrent or repeated first logins result in exactly one user and one link, and a failure between creating the user and storing the link must be safe to retry. Claims only pre-fill the profile (USERS-005).

Identity saves the pending registration with its idempotency key, email, names and date of birth before it calls Users (ARCHITECTURE-016). After an interruption it continues with these stored values, not with those of a newer token.

If the linked user has been deleted, a login does not create a new user. Reactivation is not decided (IDENTITY-004).

An unfinished registration does not block other API calls; that belongs to the permission model (AUTHORIZATION-002).

Codes, email addresses and dates of birth are never logged, also not by the provider.

## Consequences
A pending-registration state exists in Identity. How long an unfinished registration is kept is not yet decided. Users and Identity use separate schemas and roles (TECHNOLOGY-014), so user creation and linking are not one local transaction and must be made retry-safe.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. Tests cover: missing email, unverified email, two users with the same email, concurrent first logins, an interruption before and after the user is created, every limit of the code, a deleted user. For self-registration: password only, one and several passkeys, both, an email that is taken, leaving halfway, recovery without the old passkey, removing the last login method.
