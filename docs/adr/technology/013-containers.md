# TECHNOLOGY-013: Docker and Kubernetes packaging

**Status:** Accepted as tooling direction  
**Date:** 2026-12-13  
**Amended:** 2026-12-27: how the images of our applications are built.  

## Context
The core and the BFF are deployed separately.

## Decision
Separate BFF and core images; no new BC service without human approval.

## Rules and responsibilities
- One Dockerfile, `backend/apps/Dockerfile`, builds the image of either application from its executable jar. The Keycloak image is TECHNOLOGY-027.
- The base image is a patched OSS Java runtime, pinned by digest.
- The process does not run as root. The user is given as a number, so that Kubernetes can check it.
- No secret, no environment value and no Spring profile in the image (TECHNOLOGY-021).
- Health checks are needed before the first deployment. Which endpoint they use is not decided, because no unauthenticated endpoint exists (ARCHITECTURE-012).

## Consequences
Deployment complexity.

## Verification
CI builds both images and checks that each starts its application as a user other than root.
