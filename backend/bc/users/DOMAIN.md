# Users BC
UUID userId; required non-unique email; profile firstName, lastName, photo. No UserDeleted event or hard delete implementation. See docs/adr/business/users.
Users is the profile source of truth; Keycloak claims only pre-fill at registration (USERS-005).
