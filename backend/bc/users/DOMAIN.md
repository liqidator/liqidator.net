# Users BC
UUID userId; required non-unique email; profile firstName, lastName, photo. No UserDeleted event or hard delete implementation. See docs/adr/business/users.
Users is the profile source of truth; Keycloak claims only pre-fill at registration (USERS-005).
Registration: `UsersFacade.register` is idempotent per caller-supplied `registrationId`, so a caller can retry (IDENTITY-005). Email required, names optional.
Lookup and deletion (USERS-004): `find` returns the profile, or empty for an unknown or deleted user. `delete` is a soft delete: it sets `deleted_at` and keeps the row; deleting twice succeeds and keeps the first time, an unknown id throws `UserNotFoundException`. A `register` retry with the `registrationId` of a deleted user still returns that deleted user's id.
