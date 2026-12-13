# TECHNOLOGY-009: HTTP/2 for public BFF transport

**Status:** Accepted  
**Date:** 2026-12-13

## Context
Public BFF should support HTTP/2.

## Decision
BFF endpoints for web/mobile are served over HTTPS and support HTTP/2, negotiated via TLS/ALPN at the ingress; HTTP/1.1 fallback is permitted and the application does not enforce HTTP/2. API payload format is separately specified.

## Rules and responsibilities
Enable HTTP/2 at the ingress and verify ALPN/TLS negotiation and HTTP/1.1 fallback. HTTP/2 is transport, not automatically gRPC.

## Consequences
Proxy configuration and fallback behavior need tests.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
