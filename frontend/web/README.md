# Web frontend (Angular, TECHNOLOGY-017)
Standalone components. Talks only to the BFF's `/api` (types in `src/app/users/users.api.ts` follow `contracts/external/users-v1.yaml`). No tokens in the browser: the session cookie is HttpOnly, and Angular sends the `XSRF-TOKEN` cookie back as `X-XSRF-TOKEN`. A `401` starts the login (`src/app/auth.interceptor.ts`).

- `npm ci`, then `npm start`: dev server on http://localhost:4200. `proxy.conf.json` forwards `/api`, `/oauth2`, `/login`, `/logout` to the BFF on 8080 and keeps the original host, so the BFF's login redirect URI is `http://localhost:4200/login/oauth2/code/keycloak`. Use that origin only.
- `npm test -- --watch=false`: component tests (Vitest). `npm run build`: production build.
- Run the backend first: see "Run locally" in the root README.
