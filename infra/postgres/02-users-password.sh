#!/bin/bash
# Runs once at first start, after 01-provision.sql: sets the Users role's password from the environment.
set -e
psql -v ON_ERROR_STOP=1 -v pw="$LIQIDATOR_USERS_DB_PASSWORD" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<< "ALTER ROLE users PASSWORD :'pw';"
