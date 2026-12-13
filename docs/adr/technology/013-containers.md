# TECHNOLOGY-013: Docker and Kubernetes packaging

**Status:** Accepted as tooling direction  
**Date:** 2026-12-13

## Context
Local environment already supports Docker/Kubernetes.

## Decision
Separate BFF and core images; no new BC service without human approval.

## Rules and responsibilities
Pin patched OSS base images, least privilege, secrets and health checks.

## Consequences
Deployment complexity.

## Verification
Changes require review against this ADR, corresponding tests and documentation updates.
