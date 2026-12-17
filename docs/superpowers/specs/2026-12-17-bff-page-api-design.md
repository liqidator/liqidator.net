# BFF page API conventions: design

Status: approved, 2026-12-17. Decision: ARCHITECTURE-014.

## Intent
Angular talks to the BFF in terms of logical pages and frontend events, not backend resources. One GET loads a page; a POST reports something the user did. Contracts are named after pages and actions, so an Angular refactoring does not change the API and the BFF API does not mirror BC entities.

## Scope
- Applies only to Angular <-> BFF calls under `/api`.
- Not: BC-to-BC calls, gRPC contracts, infrastructure endpoints, and the framework endpoints `/oauth2/**`, `/login/**`, `/logout` (they stay documented in the contract file under the `session` tag, unchanged).
- Authentication, authorization, Keycloak, CSRF: unchanged. The 401 entry point already covers `/api/**`.

## Goals
- One convention for URLs, operation ids, schema names, identifiers, action responses and errors.
- Checked by the build, not by memory.
- The users screens follow it.

## Non-goals and anti-goals
- No code generation (hand-written Java and TypeScript stay, TECHNOLOGY-017).
- No Idempotency-Key header, no generic idempotency framework, no workflow engine, no reflection or string-based action dispatcher.
- No fragments for users (nothing needs one).
- Failure: every error answered as HTTP 200; a page API that still mirrors entities under new names.

## Decisions (agreed in conversation)
1. **Methods:** GET and POST only (HEAD/OPTIONS as the framework provides). GET changes no business state.
2. **URLs:**
   - `GET  /api/{category}/v1/pages/{page-name}`
   - `GET  /api/{category}/v1/pages/{page-name}/fragments/{fragment-name}` (exceptional)
   - `POST /api/{category}/v1/pages/{page-name}/actions/{actionName}`
   - category, page and fragment names kebab-case; action names camelCase, past tense. `/api` is the fixed mount point (security entry point, dev proxy, TECHNOLOGY-017).
   - Context a page GET needs (an id) is a query parameter: `?userId=`. Action context goes in the request body.
3. **Files:** one OpenAPI file per category and major version, `contracts/external/{category}-v1.yaml`. The version in the path matches the file name.
4. **Operation ids:** `{pageName}Page`, `{pageName}{FragmentName}Fragment`, `{pageName}{ActionName}` (camelCase). No category prefix: ids are unique per file, and there is one file per category. Hand-written clients never merge files, so cross-file collisions cannot arise.
5. **Schema names:** `{PageName}PageResponse`, `{PageName}{FragmentName}FragmentResponse`, `{PageName}{ActionName}Request` / `...Response`. No empty request schemas. Shared schemas allowed only for: `ImmutableIdentifier`, `Navigation`, `Refresh`, `Problem`, `FieldError`, and reusable read models named after what they show (e.g. `UserSummary`), never generic names (`Data`, `GenericResponse`).
6. **ImmutableIdentifier:** `type: string`, description "Immutable opaque identifier", no `readOnly` (so ids may be sent back in requests and pass the request validator). Every id property uses `$ref: '#/components/schemas/ImmutableIdentifier'`. No `format: uuid` in the contract (opaque); the BFF still rejects ids it cannot parse with 400. Java: `String` in records. TypeScript: `type ImmutableIdentifier = string` and `readonly` properties.
7. **Action response (success only):**
   ```
   status: COMPLETED (HTTP 200) | ACCEPTED (HTTP 202, defined, unused until something runs asynchronously)
   navigation?: { page: <page-name>, params?: { <name>: string } }   logical page, never an Angular route
   refresh: NONE | PAGE | FRAGMENT
   fragment?: <fragment-name>                                        only with FRAGMENT
   data?: action-specific object, omitted when empty
   ```
   Each action has its own response schema holding these fields; `Navigation` and `Refresh` are shared schemas.
8. **Errors:** RFC 9457 problem details (`application/problem+json`) with real status codes, as `GrpcErrorMapping` does today. *(My call:)* a business error carries a top-level `code` (e.g. 409 `registrationDeleted`); a validation error (400) carries `errors: [{ field?, code, message }]` (`FieldError`), one entry per violation. 401, 403, 404, 502, 504 carry neither (the 401/403 bodies Spring Security writes today stay valid). `code` is a stable camelCase string Angular may switch on; `message` is for people and never repeats personal data. Mapping: malformed or invalid input 400, no session 401, CSRF 403, unknown target 404, business rule conflict 409, core timeout 504, core failure 502.
9. **Duplicates:** Angular disables a submit while it is in flight and never retries a POST automatically. Per operation:
   - `userSubmitted`: protected by the existing `registrationId` (USERS-001/002); unchanged.
   - `deleteRequested`: naturally idempotent (USERS-004).
   - Any future action whose repetition is harmful names its protection in its contract description.
10. **Validation:** Bean Validation (`spring-boot-starter-validation`, Apache-2.0) on request records; violations become 400 with `errors[]` in one place. The email rule keeps today's regex and length as a custom constraint (must match the core; `@Email` accepts different addresses).
11. **Spring:** one `@RestController` per page in the BFF gateway (e.g. `UserManagementPageController`), mapped to `/api/{category}/v1/pages/{page-name}`. A method per GET and per action, explicit and typed. Controllers validate, call the gRPC client, map to the response record. No business rules: they stay in the BCs behind gRPC.
12. **ADR:** new ARCHITECTURE-014 "BFF page API" stating decisions 1 to 11, status Accepted (accepted by the human with this design, 2026-12-17). `contracts/external/README.md` points to it. No accepted ADR is amended.

## Users, mapped to the convention
Category `users`, file `users-v1.yaml` (replaces today's content).

| Today | New |
|---|---|
| `GET /api/v1/users` | `GET /api/users/v1/pages/user-management` -> `UserManagementPageResponse { users: UserSummary[] }` (`userManagementPage`) |
| `POST /api/v1/users` | `POST .../user-management/actions/userSubmitted` `{registrationId, email, firstName?, lastName?}` -> 200, `navigation {page: user-detail, params {userId}}`, `refresh NONE`; 409 `code: registrationDeleted` |
| `DELETE /api/v1/users/{id}` (list row) | `POST .../user-management/actions/deleteRequested` `{userId}` -> 200, `refresh PAGE`; 404 when unknown |
| `GET /api/v1/users/{id}` | `GET /api/users/v1/pages/user-detail?userId=` -> `UserDetailPageResponse` (`userDetailPage`); 404 |
| `DELETE /api/v1/users/{id}` (detail) | `POST .../user-detail/actions/deleteRequested` `{userId}` -> 200, `navigation {page: user-management}` |

`registrationId` and `userId` use `ImmutableIdentifier`. The gRPC contract and the core do not change.

Angular: `users.api.ts` gets one method per page and action, typed by hand; a small `page -> route` map turns `navigation` into router calls; components switch on `problem.errors[].code` / `code` instead of raw status where a business code exists (409). Behaviour seen by the user stays the same, except that the list reloads after a delete instead of dropping the row locally.

## Verification
- **Redocly (`redocly.yaml`, configurable rules, no new tool):** path shape and casing under `/api/{category}/v1/pages/...`, only `get`/`post` on page paths, page GETs have no request body, every operation has an operationId in camelCase, success responses of actions reference a schema ending in `Response`.
- **Contract convention test (JUnit in `bff-app`, using the swagger-parser the request validator already brings):** derivation rules a linter cannot express: operationId matches the path, schema names match the operationId, every property ending in `Id` references `ImmutableIdentifier` (*my call:* the values of the shared `Navigation.params` map are plain route strings and exempt), every action response has `status` and `refresh`, every 4xx/5xx is problem+json.
- **Contract tests (`UsersApiTest`, existing pattern):** every request and response validated against the file; one test per action and page, including errors with `errors[]`.
- **GET safety:** `FakeCore` records calls; a test asserts page GETs make only read calls. Plus review.
- **Angular:** `users.spec.ts` updated for the new client, navigation map and error codes.
- **oasdiff:** replacing the users paths is breaking by design. The task gets an optional, reviewed `contracts/external/.oasdiff-err-ignore.txt` (passed as `--err-ignore` when present). *(My call:)* PR 2 adds the users entries; a one-line follow-up PR removes them right after PR 2 is merged (step 3 below), so they cannot hide later breaking changes. The check is never switched off.
- Full `./backend/gradlew -p backend build` plus `npm test` in `frontend/web`.

## Rollout (agreed: two PRs)
1. **Standard:** ARCHITECTURE-014, README, Redocly rules, the convention test, the oasdiff ignore support. Today's `users-v1.yaml` fails the new rules, so its findings go in `.redocly.lint-ignore.yaml` (existing mechanism) with a note that PR 2 removes them; the convention test skips files not yet converted via an explicit list.
2. **Users:** contract, page controllers, Bean Validation, error mapping, Angular client and screens, tests; removes the lint-ignore entries and the skip list entry.
3. **Clean-up (one line, after PR 2 is merged):** empties `.oasdiff-err-ignore.txt`.

## Left to the builder
- Exact Redocly assertion syntax and messages.
- Controller and record names inside the BFF gateway package, following the existing package layout.
- Exact `code` strings beyond `registrationDeleted`.
- Whether `UserSummary` and the detail response share fields by `$ref` or repeat them.
