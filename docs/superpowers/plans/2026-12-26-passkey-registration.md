# Registration with password and passkeys: implementation plan

**Goal:** anyone can register at the login screen, verify their email, and log in with a password, passkeys or both.
**Design:** `docs/superpowers/specs/2026-12-26-passkey-registration-design.md`. Rules: IDENTITY-005, USERS-003, USERS-005, TECHNOLOGY-025, TECHNOLOGY-027.
**How:** test first, one independent review per pull request. All target `main`; each starts after the previous one is merged. You merge.

## Pull request 1: groundwork
1. Keycloak 26.8.4, pinned by digest. It fixes CVE-2026-133221 (skipping required actions), on which this feature depends.
   - Check: the existing browser tests pass.
2. Throwaway trial of the risky parts; results in section 7 of the design.
3. ADRs, design and this plan.

## Pull request 2: date of birth in the backend
4. **Migrations:** nullable `date_of_birth` in `users.app_user` and `identity.pending_registration`.
5. **Users:** `User`, `UsersFacade.register` and the profile take a date of birth; not in the list.
   - Check: future date, before 1900, missing; a key used before the release still returns the same user.
6. **Identity:** claim `birthdate` from the validated token into `ExternalLogin`, the pending registration and Users.
   - Check: parallel first logins, interruption after each step, unusable date, nothing in the log.

## Pull request 3: Keycloak
7. **Project and image:** `:keycloak:extension`, build rules, dependency checks, own image in `compose.yaml`.
   - Check: the normal build tests the extension against a real Keycloak container.
8. **Login methods and recovery.**
   - Check: password only, one passkey, several, both, going back, left halfway, lost passkey, other sessions ended, link used twice.
9. **Last login method.**
   - Check: console, direct action and account API all refuse it.
10. **Registration without revealing accounts.**
    - Check: page, status, headers and time are the same; limit per address; registering twice, also in parallel; outdated link.
11. **Realm and themes:** settings of section 5, texts, accessibility of the new pages.
    - Check: a profile change is refused; registration works only where it is switched on.

## Pull request 4: app and browser tests
12. "Account security" link in Angular.
13. Playwright with a virtual passkey device for every flow; `newcomer` and `email-verification.e2e.ts` adapted, because Keycloak now verifies the email itself.
14. README, implementation gaps, open questions.

## Risks
- The extension uses Keycloak internals; every upgrade must run its tests.
- Registration stays off outside the local environment until permissions exist and the ingress limits requests.
