# TECHNOLOGY-027: Keycloak extension and own image

**Status:** Accepted  
**Date:** 2026-12-26  
**Amended:** 2026-12-27: applies only to products with self-registration; which rules of Users the extension and the realm file repeat; the image contains the product's name.  
**Amends:** ARCHITECTURE-004 and ARCHITECTURE-015 (a new kind of project and its package root)  
**Related:** BUSINESS/IDENTITY-003, BUSINESS/IDENTITY-005; ARCHITECTURE-012; TECHNOLOGY-001, -007, -012, -013, -025  

## Context
This ADR applies only to a product where people register themselves with a password, passkeys or both (here IDENTITY-005). A product without self-registration needs no extension. Keycloak 26.8 does almost all of it: form, verified email, passkeys, recovery and account console. It cannot, by configuration alone:
- let a person choose a passkey instead of a password while registering;
- refuse to remove the last login method;
- recover an account without forcing a password on it;
- hide at registration and recovery, also by response time, that an email address already has an account.

## Decision
A small Keycloak extension fills these four gaps. It is built with the backend and packed, together with our themes, into our own Keycloak image.

## Rules and responsibilities
- **As little as possible.** Use a realm setting where one exists. The extension calls Keycloak's own passkey and password steps and never implements WebAuthn, password hashing, tokens or sessions itself.
- **Project.** `:keycloak:extension` in `backend/keycloak/extension`, packages `app.keycloak..`. It depends on no other project (except `:platform`) and no other project depends on it; `verifyProjectGraph` and `verifyPackageLayout` enforce both.
- **Java.** Compiled for the Java version of the Keycloak image (21), not for the 25 of our applications (TECHNOLOGY-001). Keycloak libraries are compile-only, in exactly the version of the image. No other runtime dependency.
- **No business rules and no data of ours.** It holds no profile rules beyond the check of the form, which repeats limits of Users so that the person can correct the input (the exception in TECHNOLOGY-021 Section 3): the earliest date of birth and the length of the email in the extension, and both with the length of the names in the realm file, does not call the BFF or the core, and has no tables. Identity knows nothing of it: the contract is still the token (IDENTITY-003).
- **Image.** `infra/keycloak`: the official image pinned by digest, plus the extension, the themes and the product's name (ARCHITECTURE-004). No secret in it.
- **Upgrades.** Keycloak and the extension change version together, and only with the extension's tests green. Security releases are applied promptly.

## Alternatives
- **Settings and themes only:** people with a passkey would need a password as well, and the form would tell anyone who has an account.
- **Our own registration in Angular and the BFF, with Keycloak's admin interface:** gives our backend the right to change every account, and rebuilds registration, verification and recovery.
- **A finished third-party extension:** none was found that covers these gaps; it would add another party to the most sensitive component.

## Consequences
- Some of the classes used are not a stable public interface of Keycloak. An upgrade can break the extension, so it costs more than changing a version.
- We operate and patch our own image.
- Replacing Keycloak (IDENTITY-003) means replacing the extension as well.

## Verification
Tests run against a real Keycloak container with the realm file and the extension in every build. Browser tests with a virtual passkey device cover registration, login and recovery. The tests also compare the answers and response times for known and unknown addresses at registration and recovery, one at a time and in parallel, and check that the last login method cannot be removed.
