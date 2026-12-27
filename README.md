# Digital platform v3
One shared BFF for web and mobile; core application with independently compiled bounded-context libraries. BFF -> BC and BC -> BC are permitted; BFF -> BFF is forbidden. Inter-deployment calls use gRPC/protobuf, while public BFF HTTP endpoints support HTTP/2, negotiated at the ingress with HTTP/1.1 fallback. Internal BC-to-BC calls in one runtime use Java module APIs/events, not network RPC.

Start at docs/README.md. It runs locally and is not deployed anywhere yet; `docs/implementation-gaps.md` lists what is missing. Versions must be confirmed against current support/security advisories before deployment. Build and test with `./backend/gradlew -p backend build` (needs Docker).

## Renaming the product
Change `productName` in `backend/gradle.properties`. Emails, login pages and passkey prompts follow; technical names do not contain it (ARCHITECTURE-004).

## Images
```
./backend/gradlew -p backend :apps:core-app:bootJar :apps:bff-app:bootJar
docker build -f backend/apps/Dockerfile -t core backend/apps/core-app/build/libs
docker build -f backend/apps/Dockerfile -t bff backend/apps/bff-app/build/libs
```
The settings each one needs are in its `application.yml`.

## Run locally (user management slice)
Needs Docker, JDK 25 and Node. Local development only: plaintext gRPC, non-Secure cookies, test credentials.

Shortcut: after step 1, `./run.sh` prints the URLs and credentials, waits for Enter, then does steps 2 to 4.

Anyone can register with the "Register" link on the login page, and manage passkeys and password with "Account security" in the app (IDENTITY-005). Every email, also those from Keycloak, is in Mailpit.

1. `cp .env.example .env` and change the values (`.env` is git-ignored).
2. `./backend/gradlew -p backend :keycloak:extension:image` collects the files of our Keycloak image (TECHNOLOGY-027), then `docker compose up -d --build --wait` starts PostgreSQL (5432, database `app`), Mailpit (http://localhost:8025, catches every email the app and Keycloak send) and Keycloak (8180, realm `app`, users `tester` and `newcomer`, password from `.env`, at least 12 characters). `newcomer` has no verified email, so the first login sends a link to Mailpit.
   **Existing local database** (created before the roles `identity` or `outbox` existed): add the new passwords from `.env.example` to `.env`, do step 2, then run once, leaving out the line of a role you already have:
   ```
   docker compose exec postgres psql -U postgres -d app -c "CREATE ROLE identity LOGIN" -c "CREATE SCHEMA identity AUTHORIZATION identity"
   docker compose exec postgres psql -U postgres -d app -c "CREATE ROLE outbox LOGIN" -c "CREATE SCHEMA outbox AUTHORIZATION outbox"
   docker compose exec -e POSTGRES_USER=postgres postgres bash /docker-entrypoint-initdb.d/02-role-passwords.sh
   ```
   **Existing local environment from before the neutral names** (variables in `.env` started with the product's name instead of `APP`): stop the app. Rename the variables in `.env`. Undelivered messages hold old class names and would stop all deliveries, so the first query below must return 0. If it does not, let the old version deliver them, or delete the rows of `outbox.outbox_record`; whoever waits for a code then asks for a new one. Rename the database before the first start:
   ```
   docker compose up -d --wait postgres
   docker compose exec postgres psql -U postgres -d <old name> -c "SELECT count(*) FROM outbox.outbox_record"
   docker compose exec postgres psql -U postgres -c "ALTER DATABASE <old name> RENAME TO app"
   ```
   Then recreate Keycloak as described next. Its realm has a new name too, so everyone registers again; their old users stay in the database without a login.
   **Existing Keycloak container** (also after a change of the realm file): `docker compose up -d --build --force-recreate --wait keycloak`. A new container has no volume and starts with only the test users: `tester` counts as a new account and gets a second user at the next login, and everyone who registered must register again. Their users in our database stay. A changed image recreates the container as well.
3. Core and BFF, each with `set -a; . ./.env; set +a` first and `--args=--spring.profiles.active=local`:
   - `./backend/gradlew -p backend :apps:core-app:bootRun` (HTTP 8081, gRPC 9090)
   - `./backend/gradlew -p backend :apps:bff-app:bootRun` (8080)
4. Angular: see `frontend/web/README.md` (dev server on http://localhost:4200, proxying `/api`, `/oauth2`, `/login`, `/logout` to the BFF). Open http://localhost:4200 only; the Keycloak client allows no other redirect.
