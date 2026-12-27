# BUSINESS/USERS-006: Users: creating a user needs an idempotency key

**Status:** Accepted
**Date:** 2026-12-27 (decided 2026-12-22 as part of ARCHITECTURE-016, moved here unchanged in meaning)
**Related:** ARCHITECTURE-014, -016; BUSINESS/IDENTITY-005, BUSINESS/USERS-002, -004

## Context
Repeating the creation of a user would create a second one: the email is not unique (USERS-002) and nothing else in the request identifies it.

## Decision
Creating a user requires an idempotency key (ARCHITECTURE-016), over HTTP (`userSubmitted`), gRPC (`CreateUserRequest.idempotency_key`) and the module API (`UsersFacade.register`, which also takes the caller).

## Rules and responsibilities
- **Keys of this operation never expire.** IDENTITY-005 promises exactly one user per external account. Identity calls Users and stores the link afterwards; if it fails in between and the person returns after days, an expired key would create a second user. Identity therefore saves its key with the pending registration before the call and reuses it.
- The same key with different data is a 422.
- Repeating the registration of a user who was deleted since is a 409 `userDeleted` (USERS-004).

## Consequences
- The former `registration_id` is deprecated and ignored in gRPC, because `buf` treats its removal as breaking within `v1`. A later release drops the column `app_user.registration_id` (TECHNOLOGY-006, expand-contract).

## Verification
The tests of ARCHITECTURE-016, and: an old key still returns the first user.
