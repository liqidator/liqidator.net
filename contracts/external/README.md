# Public client-facing BFF API
HTTPS; HTTP/2 supported via ALPN at the ingress, HTTP/1.1 fallback allowed. Public does not mean unauthenticated.

Each API is one OpenAPI file here, written first and versioned in its name (`users-v1.yaml`). Controllers and client types are written by hand against it; the BFF tests validate requests and responses against the file.
`./gradlew build` runs `verifyHttpContracts`: Redocly lint (rules in `redocly.yaml`, reviewed exceptions in `.redocly.lint-ignore.yaml`) and an oasdiff breaking-change check against the file on `main`. A file that is not on `main` yet is only linted.

The shape of the API Angular calls (pages, actions, names, errors) is ARCHITECTURE-014 (`docs/adr/architecture/014-bff-page-api.md`).

An intended breaking change lists the errors oasdiff prints in `.oasdiff-err-ignore.txt`, for review; delete the file once the change is on `main`.
