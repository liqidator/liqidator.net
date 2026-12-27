package app.bff;

import app.bff.gateway.IdentityProviderProperties;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The identity provider and the core the BFF talks to, shared by every test of the JVM.
 */
abstract class BffTestSupport {

	static final FakeOidcProvider OIDC = new FakeOidcProvider();
	static final FakeCore CORE = new FakeCore();

	@DynamicPropertySource
	static void fakes(DynamicPropertyRegistry registry) {
		registry.add("spring.security.oauth2.client.provider.oidc.issuer-uri", OIDC::issuer);
		registry.add("spring.grpc.client.channel.core.target", () -> "static://localhost:" + CORE.port());
	}

	static final String CSRF = "csrf-value";

	/** The contract's security scheme. */
	static final Cookie SESSION_COOKIE = new Cookie("JSESSIONID", "test-session");

	static OAuth2AuthenticationToken login() {
		var idToken = new OidcIdToken("id-token-value", Instant.now(), Instant.now().plusSeconds(300),
				Map.of("sub", "tester", "iss", OIDC.issuer()));
		var authorities = AuthorityUtils.createAuthorityList("OIDC_USER");
		return new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, idToken), authorities,
				IdentityProviderProperties.REGISTRATION_ID);
	}

	/** A session that holds the authorized client, as the login leaves it. */
	static MockHttpSession session(OAuth2AuthenticationToken who, ClientRegistrationRepository registrations,
			boolean expired) {
		var issued = Instant.now().minusSeconds(expired ? 600 : 10);
		var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-token", issued,
				issued.plusSeconds(expired ? 300 : 300));
		var refresh = new OAuth2RefreshToken("refresh-1", issued);
		var client = new OAuth2AuthorizedClient(
				registrations.findByRegistrationId(IdentityProviderProperties.REGISTRATION_ID), "tester", token,
				refresh);
		var session = new MockHttpSession();
		var request = new MockHttpServletRequest();
		request.setSession(session);
		new HttpSessionOAuth2AuthorizedClientRepository().saveAuthorizedClient(client, who, request,
				new MockHttpServletResponse());
		return session;
	}

	/** The request of a logged-in browser. */
	static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request,
			ClientRegistrationRepository registrations, boolean expired) {
		var who = login();
		return request.session(session(who, registrations, expired)).with(authentication(who)).cookie(SESSION_COOKIE);
	}

	/** With the CSRF cookie and header. */
	static MockHttpServletRequestBuilder writing(MockHttpServletRequestBuilder request) {
		return request.cookie(new Cookie("XSRF-TOKEN", CSRF)).header("X-XSRF-TOKEN", CSRF);
	}

}
