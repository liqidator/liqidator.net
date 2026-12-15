# TECHNOLOGY-017: Angular for the web frontend

**Status:** Accepted  
**Date:** 2026-12-15  

## Context
The web frontend framework was an open question. The first web feature (user management slice) needs one. The frontend consumes only the BFF's public HTTP contract (ARCHITECTURE-008) and authenticates through a BFF session cookie (ARCHITECTURE-012).

## Decision
The web frontend (`frontend/web`) is an Angular application using standalone components. The mobile frontend is not covered.

## Rules and responsibilities
Pinned versions with a committed `package-lock.json`. No direct BC or core access; only the BFF's `/api` endpoints. No tokens in browser storage: rely on the session cookie and Angular HttpClient's XSRF support (cookie-to-header). Types for the BFF API are written against the OpenAPI files in `contracts/external/`.

## Consequences
A Node toolchain beside the Gradle build. Building and testing the web app in CI is a separate step still to add.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
