package net.liqidator.app.bff;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * TECHNOLOGY-021: a missing client secret stops the BFF at startup, not at the first
 * login.
 */
class ClientSecretStartupTest extends BffTestSupport {

	@ParameterizedTest
	@ValueSource(strings = { "", "${LIQIDATOR_BFF_CLIENT_SECRET_NOT_SET_IN_TEST}" })
	void missingClientSecretStopsStartup(String secret) {
		// Command-line arguments, because default properties rank below application.yml.
		assertThatThrownBy(() -> new SpringApplicationBuilder(BffApplication.class)
			.run("--server.port=0", "--spring.security.oauth2.client.provider.keycloak.issuer-uri=" + OIDC.issuer(),
					"--spring.grpc.client.channel.core.target=static://localhost:" + CORE.port(),
					"--spring.security.oauth2.client.registration.keycloak.client-secret=" + secret)
			.close()).rootCause().hasMessageContaining("LIQIDATOR_BFF_CLIENT_SECRET is missing or empty");
	}

}
