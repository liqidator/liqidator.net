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
5. **Users:** `User`, `UsersFacade.register` take a date of birth. It stays out of `UserProfile` and gRPC, which the list shares.
   - Check: future date, before 1900, missing; a key used before the release still returns the same user.
6. **Identity:** claim `birthdate` from the validated token into `ExternalLogin`, the pending registration and Users.
   - Check: parallel first logins, interruption after each step, unusable date, nothing in the log.

## Pull request 3: Keycloak
7. **Project and image:** `:keycloak:extension`, build rules, dependency checks, own image in `compose.yaml`; `run.sh` and README build it first. The realm file stays local only and is not part of the image; a deployed realm starts with registration off.
   - Check: the normal build tests the extension against a real Keycloak container. Playwright with a virtual passkey device covers the pages; it runs against the local stack, as today, and before every pull request.
8. **Login methods and recovery.**
   - Check: password only, one passkey, several, both, going back, left halfway, lost passkey, other sessions ended, also that of the app after its token expires, link used twice, link opened in another browser than the one that asked for it, old password removed, old passkeys offered for removal.
9. **Last login method.**
   - Check: console, direct action and account API all refuse it.
10. **Registration and recovery without revealing accounts**, with the step "Your details".
    - Check, for registration, "Send again" and recovery: page, status, headers and time are the same; limit per address; mail server slow or down; the time also under load.
    - Check: a recovery request right after a registration of the same known address still sends the link.
    - Check: registering twice, also in parallel; wrong details typed by someone else are corrected; both links; outdated link.
11. **Realm and themes:** settings of section 5, date picker, texts, accessibility of the new pages.
    - Check: a profile change is refused in the console, by its API and by `kc_action`, also for "Your details"; an account without a date of birth can log in; no email or date in the Keycloak log.
12. **Existing browser tests:** `newcomer` and `email-verification.e2e.ts` adapted, because Keycloak now verifies the email itself.

## Pull request 4: app
13. "Account security" link in Angular.
14. Playwright through the whole app: every flow of section 3 ends with exactly one user with the right date of birth.
15. README, implementation gaps, open questions.

## Risks
- The extension uses Keycloak internals; every upgrade must run its tests.
- Registration stays off outside the local environment until permissions exist and the ingress limits requests.
