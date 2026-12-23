#!/usr/bin/env bash
# Runs the whole app locally (see "Run locally" in README.md): shows URLs and credentials, waits, starts.
set -euo pipefail
cd "$(dirname "$0")"

[ -f .env ] || { echo "Missing .env: run 'cp .env.example .env' and change the values." >&2; exit 1; }
set -a; . ./.env; set +a
: "${LIQIDATOR_IDENTITY_DB_PASSWORD:?missing in .env, see .env.example and 'Existing local database' in README.md}"

cat <<EOF

URLs
  Application        http://localhost:4200   (use only this origin for the app)
  BFF                http://localhost:8080
  Core (gRPC only)   localhost:9090
  Keycloak console   http://localhost:8180
  PostgreSQL         localhost:5432, database liqidator

Credentials (user / password)
  Application login  tester   / $LIQIDATOR_TEST_USER_PASSWORD
  Keycloak console   admin    / $LIQIDATOR_KEYCLOAK_ADMIN_PASSWORD
  PostgreSQL admin   postgres / $LIQIDATOR_POSTGRES_ADMIN_PASSWORD
  PostgreSQL app     users    / $LIQIDATOR_USERS_DB_PASSWORD
  PostgreSQL app     identity / $LIQIDATOR_IDENTITY_DB_PASSWORD
  BFF client secret  $LIQIDATOR_BFF_CLIENT_SECRET

EOF
read -rp "Press Enter to start (Ctrl+C to cancel)... "

# Another checkout's containers may hold our ports. Stop them (never remove: that would lose their data).
own=$(docker compose ps -q)
for id in $(docker ps -q --no-trunc --filter publish=5432 --filter publish=8180); do
  grep -qx "$id" <<< "$own" || echo "Stopped conflicting container: $(docker inspect -f '{{.Name}}' "$(docker stop "$id")")"
done

docker compose up -d --wait
[ -d frontend/web/node_modules ] || npm --prefix frontend/web ci

# Ctrl+C, or any one process exiting, stops the other two (kill 0: ng serve is npm's grandchild). PostgreSQL and Keycloak keep running.
trap 'trap "" TERM; kill 0; wait; echo "Stopped. Containers: docker compose stop"' EXIT
trap 'exit 130' INT TERM

for app in core-app bff-app; do
  ./backend/gradlew -p backend ":apps:$app:bootRun" --args=--spring.profiles.active=local &
done
NG_CLI_ANALYTICS=false npm --prefix frontend/web start &
wait -n
