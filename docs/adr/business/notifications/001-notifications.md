# BUSINESS/NOTIFICATIONS-001: Notifications: delivery ownership

**Status:** Accepted direction  
**Date:** 2026-12-13  
**Amended:** 2026-12-23: Notifications also accepts commands.  
**Amended:** 2026-12-26: emails sent by the identity provider.

## Context
Side effects must not invade Users.

## Decision
Notifications BC owns delivery and templates of everything our applications send. The emails that belong to an account at the identity provider, with its one-time links, are sent by that provider (IDENTITY-005, TECHNOLOGY-025).

## Rules and responsibilities
Consume public events, and commands that ask for one specific message (first: the email verification code, IDENTITY-005). A command is part of the Notifications `api` (TECHNOLOGY-023). The sender supplies the data; Notifications does not call the sender back. No direct Users repository.

## Consequences
Async failure handling.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
