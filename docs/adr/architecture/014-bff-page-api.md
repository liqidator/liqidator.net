# ARCHITECTURE-014: BFF page API

**Status:** Accepted  
**Date:** 2026-12-17  
**Amended:** 2026-12-22: selected actions may require an `Idempotency-Key` header (ARCHITECTURE-016); before, the header was excluded.  

## Context
ARCHITECTURE-002 and ARCHITECTURE-008 give the frontends one BFF and its public contract, but not the shape of that API. The first contract mirrors resources (`/api/v1/users/{userId}`, verbs on entities), so the API follows the backend's data rather than what a user does on a screen.

## Decision
Angular talks to the BFF in logical pages and frontend events. A GET loads a page; a POST reports something the user did. A page is a stable user experience, not an Angular component.

## Rules and responsibilities
Scope: only calls between the Angular app and the BFF under `/api`. Not BC-to-BC calls, gRPC contracts, infrastructure endpoints or the framework endpoints `/oauth2/**`, `/login/**` and `/logout`. Authentication, authorization and CSRF (ARCHITECTURE-012) are unchanged.

**Methods and URLs.** Only GET and POST (HEAD and OPTIONS as the framework provides). GET changes no business state.

- `GET /api/{category}/v1/pages/{page-name}`
- `GET /api/{category}/v1/pages/{page-name}/fragments/{fragment-name}`, only when performance, lazy loading, large data or independent refresh justify it
- `POST /api/{category}/v1/pages/{page-name}/actions/{actionName}`

Category, page and fragment names are kebab-case; action names are camelCase and past tense. A page GET takes context such as an id as a query parameter; an action takes it in the body.

**Files.** One OpenAPI file per category and major version, `contracts/external/{category}-v1.yaml`, written first; controllers and TypeScript types are written by hand against it (TECHNOLOGY-017).

**Names.** Operation ids are `{pageName}Page`, `{pageName}{FragmentName}Fragment` and `{pageName}{ActionName}`, without a category prefix (unique per file, one file per category). Schemas are `{PageName}PageResponse`, `{PageName}{FragmentName}FragmentResponse`, `{PageName}{ActionName}Request` and `...Response`. No empty request schema. Shared schemas are `ImmutableIdentifier`, `Navigation`, `Refresh`, `Problem`, `FieldError` and read models named after what they show (such as `UserSummary`), never generic names.

**Identifiers.** `ImmutableIdentifier` is a `string` with the description "Immutable opaque identifier". Every property ending in `Id` references it. It is not `readOnly`, because ids are sent back in requests, and it has no `format`; the BFF rejects an id it cannot read with 400. In TypeScript the properties are `readonly`; in Java they are `String` record components.

**Action responses** describe success only:

- `status`: `COMPLETED` (200) or `ACCEPTED` (202, for work that continues afterwards)
- `navigation` (optional): `{ page, params? }`, a logical page name, never an Angular route
- `refresh`: `NONE`, `PAGE` or `FRAGMENT`
- `fragment`: the fragment name, only with `FRAGMENT`
- `data` (optional): a typed object, omitted when empty

**Errors** are RFC 9457 problem details with a meaningful status, never 200. A business error adds a top-level `code` (409 `userDeleted`). A validation error (400) adds `errors: [{ field?, code, message }]`. 401, 403, 404, 502 and 504 need neither. `message` never repeats personal data.

**Duplicates.** Angular disables a submit while it is in flight and never retries a POST by itself. An action whose repetition would do harm names its protection in the contract description: natural idempotency, a business id in the body, or the `Idempotency-Key` header. Creating a user moves from `registrationId` to the header. ARCHITECTURE-016 says which one to use and how keys are stored.

The header is not part of every POST and never part of a GET. An action that needs it declares it in the contract as a required header with a UUID value; other actions do not declare it. For an action that requires it:
- The client creates one key per user intention, sends the same key when the user submits the unchanged form again, and creates a new one when the form changes.
- A missing or malformed key is a 400 with an `errors` entry (`idempotencyKeyMissing`, `idempotencyKeyInvalid`).
- The same key with a different request is a 422 with code `idempotencyKeyReused`.
- The same key while the first request is still running is a 409 with code `requestInProgress`.
- After a 502 or 504 the outcome is unknown; submitting again with the same key is safe.

**Spring.** One controller per page in the BFF gateway, one explicit method per GET and per action, no reflective or string-based dispatch. Controllers validate (Bean Validation), call the core and map to response records; business rules stay in the BCs.

## Alternatives
- **Resource-oriented REST:** familiar, but the frontend orchestrates several calls per screen and the API follows entities.
- **Generated clients:** removes drift, but adds two generators and their supply chain for one small API. Reconsider when there are many pages.
- **One action endpoint with a type field:** fewer URLs, no typed contract.

## Consequences
- Contracts change when a user experience changes, not when Angular components are refactored.
- A page needed by two screens is composed twice, on purpose.
- The existing users contract is replaced once; the breaking-change check gets a reviewed exception for it.

## Verification
`verifyHttpContracts` lints every contract with the rules in `contracts/external/redocly.yaml`. `ContractConventionTest` in the BFF app checks what the linter cannot express (names derived from paths, identifier and action response shapes). BFF tests validate requests and responses against the contract. GET safety is tested and reviewed. When the first action requires `Idempotency-Key`, `ContractConventionTest` also checks that the header appears only on POST actions, is required and is a UUID.
