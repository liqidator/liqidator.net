# Public client-facing BFF API
HTTPS; HTTP/2 supported via ALPN at the ingress, HTTP/1.1 fallback allowed. Public does not mean unauthenticated.

Each API is one OpenAPI file here, written first and versioned in its name (`users-v1.yaml`). Controllers and client types are written by hand against it; the BFF tests validate requests and responses against the file.
`./gradlew build` runs `verifyHttpContracts`: Redocly lint (rules in `redocly.yaml`, reviewed exceptions in `.redocly.lint-ignore.yaml`) and an oasdiff breaking-change check against the file on `main`. A file that is not on `main` yet is only linted.
