# TECHNOLOGY-025: Email delivery by SMTP

**Status:** Accepted  
**Date:** 2026-12-23  
**Amended:** 2026-12-26: Keycloak sends the emails that belong to an account.  
**Related:** BUSINESS/NOTIFICATIONS-001, BUSINESS/IDENTITY-005; TECHNOLOGY-012, -021, -022, -023, -024  

## Context
The product has to send emails, first of all verification codes (IDENTITY-005). No mail provider has been chosen. This ADR applies only to a product that sends email.

## Decision
Notifications sends email by SMTP with Spring Boot's mail starter (`spring-boot-starter-mail`). Mailpit receives the mail locally and in tests.

## Rules and responsibilities
- Our applications send email only through Notifications. Keycloak itself sends the emails that belong to an account: verification link, recovery link, "you already have an account" (IDENTITY-005). They carry one-time links that must not leave Keycloak. It uses the same mail server and sender, also only over TLS outside the local environment, with a limit per address.
- In our applications, mail types stay in its `infrastructure` package, behind a port.
- Timeouts for connecting, reading and writing are always set; JavaMail has none by default (TECHNOLOGY-024). Default 5 seconds each.
- Our applications send email from an outbox handler, never inside a database transaction. The outbox does the retries; there is no circuit breaker.
- An address that the server rejects for good is not retried. Every other failure is. Keycloak has no outbox and does not retry; the person asks for the email again.
- Deployed environments use TLS and check the server's certificate. Plaintext exists only for Mailpit.
- Host, port, user name, password and sender address come from the environment and have no default. The password is a secret.
- Recipients and message texts are never logged.

## Alternatives
- **HTTP API of a provider:** delivery reports and templates, but ties the code to one provider before one is chosen.
- **Own mail server:** delivery to the large providers is hard to keep reliable.

## Consequences
- Any provider with SMTP works, by configuration.
- Accepted by the mail server does not mean delivered; bounces are not seen.
- Before the first deployment a provider, the sender address and its SPF and DKIM records are needed.

## Verification
Tests against a real SMTP server in a container: a sent email, a rejected address, a temporary failure and a timeout. The versions and advisories of the starter's libraries and of the Mailpit image are checked when they are added.
