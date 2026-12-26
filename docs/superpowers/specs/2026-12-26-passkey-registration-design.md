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
1. "Register" on the login page; email, first name, last name, date of birth.
2. "Check your email", with "Send again". The same page for every address.
3. The link opens "How do you want to log in?": create a passkey, set a password, and "Finish" once there is at least one. A person can go back from either step.
4. Keycloak returns to the app, which creates and links the user as today (`completeLogin`).

If the link is opened in another browser, that browser finishes the account and the person then logs in normally.

**Log in:** one page with email, password and passkey. The browser may offer the passkey by itself.

**Recover:** "Forgot password?" → email → always the same answer → link → the page of step 3. "Finish" appears only after a new method was added. All other sessions end. Old passkeys stay, and the page points to the account console to review them (my call: the person may still have some of them).

**Manage:** "Account security" in the app opens Keycloak's account console: add and name a passkey, remove one, set or change the password.

**When something is interrupted**
| When | Then |
|---|---|
| Before the link is used | the link works until it expires; registering again replaces the unfinished account |
| After the link, before a method is set | recovery continues at step 3 |
| After a method is set, before the app created the user | the next login does it (IDENTITY-005) |

## 4. The extension
| Part | Does |
|---|---|
| Registration form step | checks the form; treats "email exists" like success; replaces an unfinished account |
| "Check your email" step | shows the page and sends either the link or "you already have an account" |
| "Login methods" step | the choice of step 3; required whenever a verified account has no password, passkey or external login |
| Recovery step | starts "login methods" after the recovery link |
| Passkey provider | reports the last login method as not removable |

- The page after the form is drawn by one class for new and known addresses, and the new account is not attached to the browser session. So there is no difference to forget.
- "Login methods" calls Keycloak's own passkey and password steps. A person can therefore go back or switch when a device fails.
- One limit per email address, for both kinds of email. While it is active, nothing is sent and an unfinished account is not replaced: its link must keep working.

## 5. Settings of the realm
- The email is the login name and unique. Email verification and recovery on.
- Passkeys: Keycloak's WebAuthn Passwordless policy, discoverable, user verification required.
- Accounts do not have the role `manage-account`, so the server refuses profile changes. The account console then needs the role `view-profile` in its scope, or it does not load. The page "Personal info" is taken out of its menu.
- Passwords: at least 12 characters, not the email, not on a list of common ones (my call). Temporary lockout after wrong passwords.
- Links valid for 15 minutes for recovery and 12 hours for verification (my call).

## 6. Date of birth in the backend
- The access token carries the standard claim `birthdate`. Identity saves it with the pending registration and passes it to `UsersFacade.register`; `app_user.date_of_birth` is a nullable `date`.
- The fingerprint of the idempotency key includes the date only when there is one. Otherwise a registration interrupted before the release would be rejected afterwards as "same key, other data".
- An unusable date in a token is left out, as an unusable name is today, and does not block the login.
- It is not in `ListUsers`, not on any page yet, and not in `toString()`.

## 7. What the trial showed
A throwaway extension on Keycloak 26.8.4, with a real browser and a virtual passkey device. All six scenarios passed: passkey only, password with the link opened in another browser, known address, lost passkey, left halfway, registering twice.

It also showed what the real version must do better:
- **Timing.** Page, status, address and headers were identical, but a new address took about 40 ms and a known one about 12 ms, because only one creates an account. Repeated requests could tell them apart. The real version needs an equal minimum time, and a test for it.
- **An outdated link** says "Invalid username or password". It needs a text that says what to do.
- **Admin-only profile fields** also vanish from the registration form, so they cannot make the profile read-only. Section 5 has the way that works.
- **Two passkeys with the same name** are refused by Keycloak. The page must explain it.

## 8. Risks
- Recovery is as strong as the person's mailbox.
- Two removals at the same instant could still delete the last passkeys; recovery covers it.
- Names, email and date of birth also stay in Keycloak and travel in the token between BFF and core. The browser never gets it.
- Someone can register another person's address. They get no further than one email per limit period, and the owner can always register.
