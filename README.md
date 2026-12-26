# Digital platform v3
One shared BFF for web and mobile; core application with independently compiled bounded-context libraries. BFF -> BC and BC -> BC are permitted; BFF -> BFF is forbidden. Inter-deployment calls use gRPC/protobuf, while public BFF HTTP endpoints support HTTP/2, negotiated at the ingress with HTTP/1.1 fallback. Internal BC-to-BC calls in one runtime use Java module APIs/events, not network RPC.

Start at docs/README.md. This is a design scaffold, not a verified runnable release. Versions must be confirmed against current support/security advisories before deployment. Build with `./gradlew build` in `backend/`. Running integration tests remain to be added.

## Run locally (user management slice)
Needs Docker, JDK 25 and Node. Local development only: plaintext gRPC, non-Secure cookies, test credentials.

Shortcut: after step 1, `./run.sh` prints the URLs and credentials, waits for Enter, then does steps 2 to 4.

Anyone can register with the "Register" link on the login page, and manage passkeys and password with "Account security" in the app (IDENTITY-005). Every email, also those from Keycloak, is in Mailpit.

1. `cp .env.example .env` and change the values (`.env` is git-ignored).
2. `./backend/gradlew -p backend :keycloak:extension:image` collects the files of our Keycloak image (TECHNOLOGY-027), then `docker compose up -d --build --wait` starts PostgreSQL (5432, database `liqidator`), Mailpit (http://localhost:8025, catches every email the app and Keycloak send) and Keycloak (8180, realm `liqidator`, users `tester` and `newcomer`, password from `.env`, at least 12 characters). `newcomer` has no verified email, so the first login sends a link to Mailpit.
   **Existing local database** (created before the roles `identity` or `outbox` existed): add the new passwords from `.env.example` to `.env`, do step 2, then run once, leaving out the line of a role you already have:
   ```
   docker compose exec postgres psql -U postgres -d liqidator -c "CREATE ROLE identity LOGIN" -c "CREATE SCHEMA identity AUTHORIZATION identity"
   docker compose exec postgres psql -U postgres -d liqidator -c "CREATE ROLE outbox LOGIN" -c "CREATE SCHEMA outbox AUTHORIZATION outbox"
   docker compose exec -e POSTGRES_USER=postgres postgres bash /docker-entrypoint-initdb.d/02-role-passwords.sh
   ```
   **Existing Keycloak container** (also after a change of the realm file): `docker compose up -d --build --force-recreate --wait keycloak`. A new container has no volume and starts with only the test users: `tester` counts as a new account and gets a second user at the next login, and everyone who registered must register again. Their users in our database stay. A changed image recreates the container as well.
3. Core and BFF, each with `set -a; . ./.env; set +a` first and `--args=--spring.profiles.active=local`:
   - `./backend/gradlew -p backend :apps:core-app:bootRun` (HTTP 8081, gRPC 9090)
   - `./backend/gradlew -p backend :apps:bff-app:bootRun` (8080)
4. Angular: see `frontend/web/README.md` (dev server on http://localhost:4200, proxying `/api`, `/oauth2`, `/login`, `/logout` to the BFF). Open http://localhost:4200 only; the Keycloak client allows no other redirect.
