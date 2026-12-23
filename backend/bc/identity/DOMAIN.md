# Identity BC
Links accounts of the identity provider (issuer and subject) to users (IDENTITY-006). Several accounts may belong to one user; accounts are never linked by email. Login eligibility is only proposed.

**First login (IDENTITY-005).** Users is called with an idempotency key that was saved before, so one account gets exactly one user, also after an interruption or with parallel requests. The user and the link are saved in two transactions, because they belong to two BCs.

| State | Meaning | Next |
|---|---|---|
| `NOT_STARTED` | the login has a verified email | `completeLogin` creates the user |
| `EMAIL_REQUIRED` | no verified email | `submitEmail` sends a code |
| `CODE_SENT` | a code was sent | `submitCode`, or `submitEmail` for a new code |
| `COMPLETING` | interrupted, or the login got a verified email while a code was pending | `completeLogin` continues with the saved data, or in the second case with the login's |
| `REGISTERED` | linked | |
| `USER_DELETED` | the linked user was deleted | nothing; no new user |

**Code.** 6 digits, valid for 15 minutes and one use; 5 attempts per code, a minute between codes, 5 codes in the 24 hours from the first one. A new code replaces the old one and may go to another address. Only its hash is stored. Code and send command are saved in one transaction; Notifications sends the email (TECHNOLOGY-023). A later login with a verified email needs no code.
