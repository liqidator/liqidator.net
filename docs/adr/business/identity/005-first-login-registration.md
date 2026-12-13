# BUSINESS/IDENTITY-005: Identity: first-login registration workflow

**Status:** Accepted  
**Date:** 2026-12-13

## Context
A first login with an external provider must create a user and link the external account (IDENTITY-001). Email is mandatory (USERS-002), but providers may return no email or an unverified one.

## Decision
Identity owns the workflow. On an authenticated request whose external account is not linked, Identity takes the profile claims, calls the Users public API to create the user, and stores the link (IDENTITY-006). If the token carries no email or `email_verified` is not true, registration stays pending: the user must enter an email and verify it before the user is created.

## Rules and responsibilities
Identity may depend on the Users public API; Users must never depend on Identity. Never match or link an existing user by email. The workflow is idempotent per external account: concurrent or repeated first logins result in exactly one user and one link, and a failure between creating the user and storing the link must be safe to retry. Claims only pre-fill the profile (USERS-005).

## Consequences
A pending-registration state exists in Identity. How the verification message is delivered is not yet decided. Users and Identity use separate schemas and roles (TECHNOLOGY-014), so user creation and linking are not one local transaction and must be made retry-safe.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates. Tests cover: missing email, unverified email, two users with the same email, concurrent first logins.
