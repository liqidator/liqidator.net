# Registration with password and passkeys: design

Status: approved, 2026-12-26. Decisions: IDENTITY-005, USERS-003, USERS-005, TECHNOLOGY-025, TECHNOLOGY-027.
"(My call)" marks a choice made while writing.

## 1. Intent
Anyone can create an account at the login screen, prove their email, and then log in with a password, passkeys or both.

**Goals:** a password is never forced on a passkey user; no account without a way to log in; nobody learns from us who has an account; exactly one user per account.

**Non-goals:** changing the email, renaming a passkey after it is created, social logins, a second factor, permissions, a production setup of Keycloak.

**It has failed if** a person who lost their only passkey cannot get back in, or if the registration form reveals who is registered.

## 2. Approaches
| | Approach | Trade-off | |
|---|---|---|---|
| A | Keycloak settings and a theme | no code, but forces a password and reveals registered emails | rejected |
| **B** | **Keycloak with a small extension** | four gaps closed with Keycloak's own steps; tests needed at every upgrade | **chosen** |
| C | Our own form in Angular and the BFF | full control of the look, but our backend would administer accounts and rebuild verification and recovery | rejected |

## 3. Flows
**Register**
1. "Register" on the login page; email, first name, last name, date of birth with the browser's calendar picker. All required.
2. "Check your email", with "Send again". The same page for every address.
3. The link opens "Are these your details?": names and date of birth, which the person confirms or corrects. The form was filled in before the email was proven, so someone else may have typed them.
4. "How do you want to log in?": create a passkey, set a password, and "Finish" once there is at least one. A person can go back from either step.
5. Keycloak returns to the app, which creates and links the user as today (`completeLogin`).

If the link is opened in another browser, that browser finishes the account and the person then logs in normally.

**Log in:** one page with email, password and passkey. The browser may offer the passkey by itself.

**Recover:** "Forgot password?" → email → always the same answer → link → step 4 (step 3 first, if the account was never finished). "Finish" appears only after a new method was added. Then:
- An old password that was not replaced is removed: it is forgotten or known to someone else (my call).
- Old passkeys are listed by name, each with "Remove" once there is a new method. They stay unless the person removes them, who may have lost only one of several (my call).
- All other sessions at Keycloak end. A session of the app ends at the latest when its access token has to be refreshed (5 minutes by default), because the BFF is not told about it.

**Manage:** "Account security" in the app opens Keycloak's account console: add and name a passkey, remove one, set or change the password.

**When something is interrupted**
| When | Then |
|---|---|
| Before the link is used | the link works until it expires; registering again takes over the newly entered details and sends another link; both links work until one is used |
| After the link, before a method is set | recovery continues at step 3 |
| After a method is set, before the app created the user | the next login does it (IDENTITY-005) |

## 4. The extension
| Part | Does |
|---|---|
| Registration form step | checks the form; treats "email exists" like success; for an account whose email is not proven yet it takes over the new details |
| "Check your email" step | shows the page and sends either the link or "you already have an account" |
| "Your details" step | step 3; cannot be started from a login link (`kc_action`), which would reopen profile editing; required for a self-registered account until it has a login method |
| "Login methods" step | the choice of step 4; required whenever a verified account has no password, passkey or external login |
| Recovery step | sends the recovery link in place of Keycloak's own step, then starts "login methods" |
| Passkey provider | reports the last login method as not removable |

- The page after the form is drawn by one class for new and known addresses, and the new account is not attached to the browser session. So there is no difference to forget.
- "Login methods" calls Keycloak's own passkey and password steps. A person can therefore go back or switch when a device fails.
- Once the link was opened, a registration changes nothing in the account any more, even if it has no login method yet. Otherwise someone could change the details after the owner confirmed them. The owner gets the "you already have an account" email, which points to recovery.
- An unfinished account is never deleted by a new registration. Otherwise anyone could make the owner's link invalid again and again.
- **Same time for every answer**, at registration, "Send again" and recovery: the request does the same work for every address; looking up, creating or changing the account and sending the email all happen after the answer. The page therefore cannot report that sending failed; it says what to do if nothing arrives.
- One email per address in 60 seconds, counted separately for registration and for recovery (my call). While a limit is active nothing is sent, and the page looks the same. The two must stay separate: otherwise anyone could block a person's recovery by registering their address again and again. Repeated recovery requests are harmless, because each email that is sent has a working link.

## 5. Settings of the realm
- The email is the login name and unique. Email verification and recovery on.
- Passkeys: Keycloak's WebAuthn Passwordless policy, discoverable, user verification required.
- Profile changes are closed in both places: accounts do not have the role `manage-account`, which the account console and its API need, and the actions `UPDATE_PROFILE` and `UPDATE_EMAIL` are disabled, which a link to the login page could otherwise start. The account console then needs the role `view-profile` in its scope, or it does not load. The page "Personal info" is taken out of its menu.
- `VERIFY_PROFILE` is disabled. Otherwise accounts without a date of birth, which USERS-003 allows, would be asked for it at every login. Only registration requires the date.
- Keycloak logs failed logins with the login name, which is the email. Its event log is set up without it (IDENTITY-005).
- Passwords: at least 12 characters, not the email, not on a list of common ones (my call). Temporary lockout after wrong passwords.
- Links valid for 15 minutes for recovery and 12 hours for verification (my call).

## 6. Date of birth in the backend
- The access token carries the standard claim `birthdate`. Identity saves it with the pending registration and passes it to `UsersFacade.register`; `app_user.date_of_birth` is a nullable `date`.
- The fingerprint of the idempotency key includes the date only when there is one. Otherwise a registration interrupted before the release would be rejected afterwards as "same key, other data".
- An unusable date in a token is left out, as an unusable name is today, and does not block the login.
- It is not in `ListUsers`, not on any page yet, and not in `toString()`. The list and a single user share one type today, so the date stays out of `UserProfile` and of the gRPC contract until a page needs it.

## 7. What the trial showed
A throwaway extension on Keycloak 26.8.4, with a real browser and a virtual passkey device. All six scenarios passed: passkey only, password with the link opened in another browser, known address, lost passkey, left halfway, registering twice. The first of them also showed that the last passkey cannot be removed.

Its realm had no `UPDATE_PROFILE` action, so it did not test that way to change a profile. The step "Your details", keeping an unfinished account and sending after the answer were decided after the trial; pull request 3 proves them.

It also showed what the real version must do better:
- **Timing.** Page, status, address and headers were identical, but a new address took about 40 ms and a known one about 12 ms, because only one creates an account. Repeated requests could tell them apart. The real version needs the same time for every answer, and a test for it. Recovery has the same problem: Keycloak sends that email before it answers.
- **An outdated link** says "Invalid username or password". It needs a text that says what to do.
- **Admin-only profile fields** also vanish from the registration form, so they cannot make the profile read-only. Section 5 has the way that works.
- **Two passkeys with the same name** are refused by Keycloak. The page must explain it.

## 8. Risks
- Recovery is as strong as the person's mailbox.
- Two removals at the same instant could still delete the last passkeys; recovery covers it.
- Names, email and date of birth also stay in Keycloak and travel in the token between BFF and core. The browser never gets it.
- Someone can register another person's address. The owner then gets at most one registration email and one recovery email a minute, and nothing the other person typed is kept unless the owner confirms it.
- An account at Keycloak has a unique email, and nothing is linked by email. A later login with Google and an email that already has an account needs its own decision.
