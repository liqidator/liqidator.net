# Notifications BC
Owns delivery and templates (NOTIFICATIONS-001). Other BCs publish a command from its `api` package; they do not call it. It has no database.

**`SendEmailVerificationCodeV1`** sends the code of IDENTITY-005 by SMTP (TECHNOLOGY-025).
- Sent at least once. After a crash the same email may arrive twice; it holds the same code, so that does no harm and there is no inbox.
- An expired code is not sent, and an address the server rejects is not tried again. Both end with a warning in the log, without address or code, and are counted for the alerts `EmailsExpired` and `EmailsRejected` (TECHNOLOGY-026). The publisher is not told.
- Every other failure is retried by the outbox.
- "Accepted by the mail server" does not mean delivered; bounces are not seen.
