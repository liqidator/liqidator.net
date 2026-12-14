# Users BC
UUID userId; required non-unique email; profile firstName, lastName, photo. No UserDeleted event or hard delete implementation. See docs/adr/business/users.
Users is the profile source of truth; Keycloak claims only pre-fill at registration (USERS-005).
Registration: `UsersFacade.register` is idempotent per caller-supplied `registrationId`, so a caller can retry (IDENTITY-005). Email required, names optional.
