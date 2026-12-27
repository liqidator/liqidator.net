# ARCHITECTURE-004: Neutral technical names, one place for the product's name

**Status:** Accepted
**Date:** 2026-12-13
**Amended:** 2026-12-22: package root for shared libraries (ARCHITECTURE-015).
**Amended:** 2026-12-26: package root for the Keycloak extension (TECHNOLOGY-027).
**Amended:** 2026-12-27: the base package is `app`; technical names no longer contain the name of the product.

## Context
Packages must be predictable for module discovery. The product's name can still change. Packages, contracts, configuration keys and database names cannot refer to a variable, so a name inside them has to be changed in hundreds of places, and in every environment.

## Decision
1. Technical names are neutral: they say what a thing is, not which product it belongs to. All backend packages start with `app`.
2. The name people see is written once, as `productName` in `backend/gradle.properties`. The build passes it on to whatever shows it.

## Rules and responsibilities
**Packages.**

| Root | Content |
|---|---|
| `app.core` | the core app; each direct child is one BC (`app.core.<bc>`) |
| `app.bff` | the BFF |
| `app.shared.<topic>` | shared libraries (ARCHITECTURE-015) |
| `app.contracts.<name>.v<n>` | code generated from contracts |
| `app.keycloak` | the Keycloak extension, if there is one (TECHNOLOGY-027) |

**Other technical names.** Configuration keys `app.*`, environment variables `APP_*`, metrics `app.*`, the identity provider's realm `app`, clients and audiences `bff` and `core`, protobuf packages `<name>.v<n>`.

**The product's name** reaches emails through `app.notifications.product-name`, and the login pages and passkeys through `PRODUCT_NAME` in our Keycloak image. No other file contains it. Two exceptions: finished plans and reviews, and links to the repository on GitHub, such as those in the alert rules.

**Names that belong to a replaceable product** (Keycloak) stay where that product is configured or extended: TECHNOLOGY-007.

## Alternatives
- **Company or product in the package name (`com.example.product`):** the usual convention, which prevents clashes between published libraries. We publish none, and it is what made the name hard to change.
- **The name as a variable in the build:** Java sources cannot use it without generating them.

## Consequences
- Renaming the product changes one line. Passkeys keep working, because they belong to the domain and not to the name.
- Renaming a technical name later still affects generated code, stored message names (TECHNOLOGY-023) and every environment.
- If a library is ever published, it needs a package root of its own.

## Verification
`verifyPackageLayout` checks the package roots. `verifyProductName` fails if the product's name appears in any other file, apart from those two exceptions.
