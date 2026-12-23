#!/bin/bash
# Runs once at first start, after 01-provision.sql: sets the passwords of the BC roles from the environment.
set -e
psql -v ON_ERROR_STOP=1 -v users="$LIQIDATOR_USERS_DB_PASSWORD" -v identity="$LIQIDATOR_IDENTITY_DB_PASSWORD" \
  -v outbox="$LIQIDATOR_OUTBOX_DB_PASSWORD" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  <<< "ALTER ROLE users PASSWORD :'users'; ALTER ROLE identity PASSWORD :'identity'; ALTER ROLE outbox PASSWORD :'outbox';"
