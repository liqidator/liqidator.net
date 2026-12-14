Task 5 review: removal of the unauthenticated BFF endpoint (`/api/status`)

**Scope:** baseline 547e43e, branch phase-0, task commit edb424c. `git diff 547e43e` contains exactly two changes and nothing else, committed or uncommitted:
- deletion of `StatusController.java`
- one added line in `docs/implementation-gaps.md`

`git status --short` showed only `?? .claude/` before and after the review.

## 1. Acceptance criteria
- **Step 1 (endpoint exists) — PASS (historical).** The baseline diff shows `StatusController` was `@RestController` with `@GetMapping("/api/status")`, so the Step 1 grep would have listed it.
- **Step 2 (delete it; ChannelGateway stays a bean) — PASS.**
  - The file is deleted in edb424c.
  - `/home/liqidator/projects/liqidator.net/backend/bff/gateway/src/main/java/net/liqidator/app/bff/gateway/ChannelGateway.java:3` is still a `@Service`.
  - It lives in `net.liqidator.app.bff.gateway`, under `BffApplication`'s package (`net.liqidator.app.bff`), so component scanning still picks it up.
  - The jar starts cleanly.
- **Step 3 (grep empty, build green) — PASS.**
  - I re-ran `grep -rn '@GetMapping\|@RequestMapping\|@RestController' backend/apps/bff-app/src backend/bff`: no output, exit code 1.
  - The build is green (section 6).
- **Step 4 (docs) — PASS.** `/home/liqidator/projects/liqidator.net/docs/implementation-gaps.md:10` contains the prescribed sentence word for word.
- **Step 5 (commit) — PASS.** The message is "Remove unauthenticated /api/status (ARCHITECTURE-005)" and ends with the required Co-Authored-By line.
- **Done-when — PASS.** The grep returns nothing and the build is green.
- **Executor's extra runtime check — confirmed independently.**
  - I started `bff-app-0.1.0-SNAPSHOT.jar` on port 18089: Tomcat started.
  - `GET /api/status` returned 404 and `GET /` returned 404.
  - I then stopped the process I started (confirmed stopped).

## 2. ADR compliance
- **ARCHITECTURE-005 ("Authenticate and authorize both public and private endpoints") — PASS.**
  - The only unauthenticated HTTP endpoint is gone. The source grep and the runtime 404 prove it.
  - The BFF now has no application endpoints. Its only sources are `BffApplication.java` and `ChannelGateway.java`.
- **ARCHITECTURE-012 ("Unauthenticated endpoints are limited to explicitly listed health/readiness probes") — PASS.**
  - No unlisted unauthenticated endpoint remains.
  - Spring Boot's default `/error` handler is still served. That is framework behaviour, not an application endpoint (see F3).
  - Health probes are deferred to Phase 7, as recorded at `implementation-gaps.md:10`.
- **ARCHITECTURE-002 (single BFF, owns no domain state) — PASS / unaffected.** The BFF stays one deployable. `ChannelGateway` stays and holds no domain state.
- **ARCHITECTURE-006 (communication graph) — PASS / unaffected.**
  - `/home/liqidator/projects/liqidator.net/backend/apps/bff-app/build.gradle.kts` still depends only on `:bff:gateway` and webmvc.
  - The `verifyProjectGraph` check passed in the build.
- **TECHNOLOGY-009 (HTTP/2 for the public BFF) — PASS / unaffected.**
  - `/home/liqidator/projects/liqidator.net/backend/apps/bff-app/src/main/resources/application.yml:1-3` still sets `server.http2.enabled: true`.
  - TLS/ALPN at the ingress is still unverified, as an existing gap already records.

## 3. Spring Modulith compliance
- The BFF is not a Modulith application and the task does not touch module boundaries.
- `net.liqidator.app.core.ArchitectureTest` in core-app (`verify()` plus the module-detection test) ran: 2 tests, 0 failures, 0 errors, 0 skipped.
- No cycles and no internal-package access were introduced.

## 4. DDD boundary compliance
NOT_APPLICABLE beyond the following: no domain, BC or persistence code was touched; the BFF still owns no domain state.

## 5. Code quality
- The deletion is minimal and clean.
- No dangling references remain in code, config or contracts. `git grep -i "api/status\|StatusController"` finds matches only in the plan's own Task 5 text, lines 228, 231, 232 and 235 of `docs/superpowers/plans/2026-12-13-phase-0-build-foundation.md`, which are historical.
- `contracts/external` and `contracts/integration` contain no reference.
- `ChannelGateway` is now a bean with no consumer. The plan wants this.

## 6. Test verification
- **Build:** `./backend/gradlew -p backend clean build --no-build-cache` inside WSL gave exit code 0, BUILD SUCCESSFUL, 52 actionable tasks / 52 executed.
- **Test results:**
  - `net.liqidator.app.core.ArchitectureTest`: tests=2, failures=0, errors=0, skipped=0.
  - `:apps:bff-app:test`: NO-SOURCE. The BFF has no tests.
- **Grep check:** the Step 1/3 grep exited 1 with no output.
- **Runtime probe:** `java -jar bff-app-0.1.0-SNAPSHOT.jar --server.port=18089` returned 404 for `/api/status` and 404 for `/`. The process was killed and confirmed stopped, and the temporary logs were removed.

## 7. Findings
**F1 — LOW, non-blocking**
- **Where:** `/home/liqidator/projects/liqidator.net/docs/implementation-gaps.md:2`
- **ADR / criterion:** documentation accuracy (ARCHITECTURE-010, TECHNOLOGY-010)
- **Evidence:** the line says "CycloneDX ... not yet wired". It has been stale since Task 3, and line 8 of the same file says the SBOMs are generated. This was not introduced by Task 5.
- **Required correction:** reword it in Task 6, when the license gate lands.

**F2 — LOW, non-blocking**
- **Where:** `backend/apps/bff-app` (no test sources)
- **ADR / criterion:** ARCHITECTURE-005 and ARCHITECTURE-012 Verification ("corresponding tests")
- **Evidence:**
  - "No endpoints" is enforced only by a manual grep.
  - There is no Spring Security in the BFF, so a newly added controller would be unauthenticated by default and nothing automated would catch it.
  - The plan accepts this until Phase 4.
- **Required correction:** none for Task 5. Phase 4 should add Spring Security with deny-by-default plus a test.

**F3 — LOW, non-blocking**
- **Where:** BFF runtime (Spring Boot default)
- **ADR / criterion:** ARCHITECTURE-012 ("unauthenticated endpoints limited to explicitly listed probes")
- **Evidence:** the default `/error` handler still answers unauthenticated requests. It is framework behaviour, not an app endpoint.
- **Required correction:** cover it when Phase 4 security and Phase 7 probes are designed.

## 8. Verdict
APPROVED_WITH_NON_BLOCKING_FINDINGS

Not checked: the BFF's behaviour over TLS/HTTP/2 (that needs an ingress, which isn't in scope). Risk: until Phase 4 adds security, any new BFF controller would be exposed without authentication and no automated check would catch it.
