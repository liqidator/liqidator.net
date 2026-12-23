# TECHNOLOGY-026: Metrics and alerts

**Status:** Accepted  
**Date:** 2026-12-23  
**Related:** ARCHITECTURE-012, ARCHITECTURE-015; TECHNOLOGY-003, -012, -021, -023, -025  

## Context
Messages between BCs that are not delivered show up only in the core's log. An alert on failed messages alone would miss the likeliest problem: when the mail server is down, a verification code expires after 15 minutes and its message then completes without an email, long before it would count as failed. The core has no web server, and no metrics server has been chosen.

## Decision
The core sends metrics by OTLP, with Micrometer and Spring Boot, to a metrics server. That server evaluates our rules and sends the alerts. The rules are Prometheus rule files in this repository (`infra/monitoring`).

## Rules and responsibilities
- The core opens no port for metrics and gets no web server for them (ARCHITECTURE-012).
- Only metrics that a rule uses are sent; everything else is switched off by configuration. A new metric comes with its rule.
- Labels have few, fixed values, such as status, reason and instance. Never an address, user id, message key or error text.
- A library's own metrics are preferred to our own queries. The outbox numbers come from Namastack's observability module, used only inside `liqidator-outbox-spring-boot-starter`.
- A BC that gives up work without a failure, as Notifications does with an expired code or a rejected address, counts it.
- Every alert needs a person to act, names its section in the operator guide, and is tested. Missing measurements raise an alert too.
- Address and access token of the metrics server come from the environment and have no default (TECHNOLOGY-021); the token is a secret. Deployed environments use HTTPS. The `local` profile sends nothing.
- An unreachable metrics server never stops the delivery of messages.
- Alerts do not go through the mail provider that sends our own emails.

## Alternatives
- **Prometheus fetches from an endpoint of the core:** the usual way, but needs a web server and a port that must be secured.
- **The core sends alerts itself:** no extra server, but a dead core reports nothing.
- **A scheduled query of the outbox table:** sees neither emails that were given up nor its own failure.

## Consequences
- Before the first deployment a metrics server that accepts OTLP and runs Prometheus rules is needed, and a decision who is alerted and how.
- If the metrics server itself is down, nobody is alerted. A hosted service watches itself; an own one needs a second watcher.
- Metric names belong to Namastack and may change with an upgrade; a test finds that.
- Tracing, dashboards, log collection, metrics of the BFF and health probes are not decided here.

## Verification
- Core, PostgreSQL and a real Prometheus in containers: every metric arrives under the name its rule uses, and nothing else arrives.
- The rules run against made-up histories in every build: each alert fires when it should and stays silent in normal operation.
- With an unreachable metrics server the core starts and delivers messages.
- Versions and advisories of the added libraries and images are checked when they are added.
