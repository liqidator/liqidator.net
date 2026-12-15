package net.liqidator.app.bff;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The identity provider and the core the BFF talks to, shared by every test of the JVM. */
abstract class BffTestSupport {
    static final FakeOidcProvider OIDC = new FakeOidcProvider();
    static final FakeCore CORE = new FakeCore();

    @DynamicPropertySource
    static void fakes(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.client.provider.keycloak.issuer-uri", OIDC::issuer);
        registry.add("spring.grpc.client.channel.core.target", () -> "static://localhost:" + CORE.port());
    }
}
