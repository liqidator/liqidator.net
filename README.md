# Digital platform v3
One shared BFF for web and mobile; core application with independently compiled bounded-context libraries. BFF -> BC and BC -> BC are permitted; BFF -> BFF is forbidden. Inter-deployment calls use gRPC/protobuf, while public BFF HTTP endpoints support HTTP/2, negotiated at the ingress with HTTP/1.1 fallback. Internal BC-to-BC calls in one runtime use Java module APIs/events, not network RPC.

Start at docs/README.md. This is a design scaffold, not a verified runnable release. Versions must be confirmed against current support/security advisories before deployment. Build with `./gradlew build` in `backend/`. Running integration tests remain to be added.
