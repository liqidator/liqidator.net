# Users BC
UUID userId; required non-unique email; profile firstName, lastName, photo. No UserDeleted event or hard delete implementation. See docs/adr/business/users.
Users is the profile source of truth; Keycloak claims only pre-fill at registration (USERS-005).
Registration: `UsersFacade.register` is safe to repeat (ARCHITECTURE-016, IDENTITY-005): the same caller, idempotency key and data return the first userId; the same key with other data is rejected. The key is stored in `idempotency_key` in the same transaction as the user and never expires. Email required, names optional.
Lookup and deletion (USERS-004): `find` returns the profile, or empty for an unknown or deleted user. `delete` is a soft delete: it sets `deleted_at` and keeps the row; deleting twice succeeds and keeps the first time, an unknown id throws `UserNotFoundException`. Repeating the `register` call of a user who has been deleted since still returns that user's id.
