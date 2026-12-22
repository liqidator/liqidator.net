# TECHNOLOGY-024: Resilience of remote calls

**Status:** Accepted  
**Date:** 2026-12-22  
**Related:** ARCHITECTURE-006, -015, -016; TECHNOLOGY-008, -018, -021, -023  

## Context
The only remote call between our own applications is BFF to core over gRPC. It has a deadline (`liqidator.bff.core.deadline`, default 5 s) and nothing else. BCs call each other inside one process. Calls to external systems, and to a BC that a human may later decide to extract, will need more.

## Decision
- **Timeout:** every synchronous remote call has one. It cannot be switched off.
- **Retry:** Spring Framework's own support (`RetryTemplate`, `@Retryable`), which has backoff and jitter. No extra library.
- **Circuit breaker, and bulkhead or rate limiter if ever needed:** Resilience4j. Its release 2.4.0 adds Spring Boot 4 support. The dependency is added with the first integration that turns one on.

The shared parts live in `liqidator-resilience-spring-boot-starter` (ARCHITECTURE-015).

## Rules and responsibilities
| Call | Timeout | Retry | Circuit breaker |
|---|---|---|---|
| Angular to BFF | browser | never automatic for POST (ARCHITECTURE-014) | no |
| BFF to core | required | off | off |
| BC to BC in the core | no | no | no |
| Outbox handler inside the core | no | by the outbox (TECHNOLOGY-023) | no |
| BC to an external system or a remote BC | required | only if safe to repeat | decided per integration |

- **Retry only what is safe to repeat:** a read, a naturally idempotent operation, or one with a business id or idempotency key. Retry only transient errors (`UNAVAILABLE`, not `INVALID_ARGUMENT`). All attempts together stay within the caller's deadline.
- **BFF to core:** the core is the BFF's only backend, so an open breaker would still mean an error page. The deadline already limits waiting. Turn the breaker on if measurements show the BFF running out of threads.
- **Breaker and durable messages:** an open breaker counts as a technical failure. The entry stays in the outbox and is retried later.
- **No remote call inside a database transaction** (`.claude/rules/persistence.md`).
- **Bulkhead:** only when one slow integration can exhaust threads or connections that others need.
- **Rate limiting** of public traffic belongs at the ingress. A limiter in the application is for respecting an external system's quota.

**Configuration.** Defaults under `liqidator.reliability.retry.*` and `.circuit-breaker.*`, with overrides per named integration. `enabled` is `false` by default for both. Disabled means the call is made once, directly, still with its timeout.

## Alternatives
- **Resilience4j for retry too:** one library for everything, but duplicates what Spring already provides.
- **Spring Cloud Circuit Breaker:** an abstraction over Resilience4j; useful only if we expected to replace it.
- **Resilience in the infrastructure (service mesh):** no mesh exists, and it cannot know which operations are safe to repeat.

## Consequences
- Nothing changes for today's calls.
- Each new integration states its timeout, its retry safety and whether it needs a breaker.

## Verification
Tests per integration: timeout, retry of a transient error, no retry of a permanent one, no retry of an unsafe operation, and an open breaker that leaves the message in the outbox. Resilience4j's version, advisories and exact Spring Boot 4 module are checked when it is added.
