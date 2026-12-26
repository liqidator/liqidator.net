# Web frontend (Angular, TECHNOLOGY-017)
Standalone components. Talks only to the BFF's `/api` (types in `users.api.ts` and `registration.api.ts` follow `users-v1.yaml` and `identity-v1.yaml` in `contracts/external`). No tokens in the browser: the session cookie is HttpOnly, and Angular sends the `XSRF-TOKEN` cookie back as `X-XSRF-TOKEN`. A `401` starts the login (`src/app/auth.interceptor.ts`).

- `npm ci`, then `npm start`: dev server on http://localhost:4200. `proxy.conf.json` forwards `/api`, `/oauth2`, `/login`, `/logout` to the BFF on 8080 and keeps the original host, so the BFF's login redirect URI is `http://localhost:4200/login/oauth2/code/keycloak`. Use that origin only.
- `npm test -- --watch=false`: component tests (Vitest). `npm run build`: production build.
- Run the backend first: see "Run locally" in the root README.
- `npm run e2e`: Playwright (`e2e/`) against the running stack; set `LIQIDATOR_TEST_USER_PASSWORD` (from `.env`). It needs Chromium's system libraries; where you have no root, see `docs/implementation-gaps.md`. `passkeys.e2e.ts` uses a virtual passkey device. `email-verification.e2e.ts` verifies the email of `newcomer`, so it passes once per Keycloak container: before another run, `docker compose up -d --force-recreate --wait keycloak`.
