package net.liqidator.app.bff;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.grpc.Status;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
class UsersApiTest extends BffTestSupport {

	private static final String SPEC = Path.of("../../../contracts/external/users-v1.yaml").toUri().toString();

	private static final String CSRF = "csrf-value";

	private static final Cookie SESSION_COOKIE = new Cookie("JSESSIONID", "test-session"); // the
																							// contract's
																							// security
																							// scheme

	@Autowired
	MockMvc mvc;

	@Autowired
	ClientRegistrationRepository registrations;

	@BeforeEach
	void reset() {
		CORE.reset();
		OIDC.reset();
	}

	// --- helpers
	// -----------------------------------------------------------------------------------------------

	private OAuth2AuthenticationToken login() {
		var idToken = new OidcIdToken("id-token-value", Instant.now(), Instant.now().plusSeconds(300),
				Map.of("sub", "tester", "iss", OIDC.issuer()));
		var authorities = AuthorityUtils.createAuthorityList("OIDC_USER");
		return new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, idToken), authorities, "keycloak");
	}

	/** A session that holds the authorized client, as the login leaves it. */
	private MockHttpSession session(OAuth2AuthenticationToken who, boolean expired) {
		var issued = Instant.now().minusSeconds(expired ? 600 : 10);
		var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access-token", issued,
				issued.plusSeconds(expired ? 300 : 300));
		var refresh = new OAuth2RefreshToken("refresh-1", issued);
		var client = new OAuth2AuthorizedClient(registrations.findByRegistrationId("keycloak"), "tester", token,
				refresh);
		var session = new MockHttpSession();
		var request = new MockHttpServletRequest();
		request.setSession(session);
		new HttpSessionOAuth2AuthorizedClientRepository().saveAuthorizedClient(client, who, request,
				new MockHttpServletResponse());
		return session;
	}

	private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, boolean expired) {
		var who = login();
		return request.session(session(who, expired)).with(authentication(who)).cookie(SESSION_COOKIE);
	}

	private MockHttpServletRequestBuilder writing(MockHttpServletRequestBuilder request) {
		return request.cookie(new Cookie("XSRF-TOKEN", CSRF)).header("X-XSRF-TOKEN", CSRF);
	}

	private static final String LIST = "/api/users/v1/pages/user-management";

	private static final String DETAIL = "/api/users/v1/pages/user-detail";

	private static final String SUBMITTED = LIST + "/actions/userSubmitted";

	private static final String LIST_DELETE = LIST + "/actions/deleteRequested";

	private static final String DETAIL_DELETE = DETAIL + "/actions/deleteRequested";

	private static String body(String email) {
		return """
				{"email":"%s","firstName":"Ada","lastName":"Lovelace"}""".formatted(email);
	}

	private ResultActions submit(Object key, String json) throws Exception {
		return mvc.perform(as(writing(post(SUBMITTED)), false).header("Idempotency-Key", key)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private ResultActions act(String url, String json) throws Exception {
		return mvc.perform(as(writing(post(url)), false).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions create(UUID key) throws Exception {
		return submit(key, body("ada@example.com"));
	}

	private ResultActions delete(String url, Object userId) throws Exception {
		return act(url, "{\"userId\":\"" + userId + "\"}");
	}

	private ResultActions detail(Object userId) throws Exception {
		return mvc.perform(as(get(DETAIL).queryParam("userId", userId.toString()), false));
	}

	private String userId(ResultActions created) throws Exception {
		return com.jayway.jsonpath.JsonPath.read(created.andReturn().getResponse().getContentAsString(),
				"$.navigation.params.userId");
	}

	// --- tests
	// -------------------------------------------------------------------------------------------------

	@Test
	void apiWithoutSessionIs401NotRedirect() throws Exception {
		mvc.perform(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()).cookie(SESSION_COOKIE))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void postWithoutSessionIs401EvenWithoutCsrf() throws Exception {
		// outside the contract: a first call has no XSRF cookie to copy
		mvc.perform(post(SUBMITTED).cookie(SESSION_COOKIE)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("ada@example.com"))).andExpect(status().isUnauthorized());
	}

	@Test
	void postWithoutCsrfIs403() throws Exception {
		mvc.perform(as(post(SUBMITTED), false).contentType(MediaType.APPLICATION_JSON).content(body("ada@example.com")))
			.andExpect(status().isForbidden());
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void submittedUserForwardsBearerTokenAndNavigatesToItsDetail() throws Exception {
		var created = create(UUID.randomUUID()).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("COMPLETED"))
			.andExpect(jsonPath("$.refresh").value("NONE"))
			.andExpect(jsonPath("$.navigation.page").value("user-detail"))
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.authorizations).containsExactly("Bearer access-token");

		detail(userId(created)).andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("ada@example.com"))
			.andExpect(jsonPath("$.firstName").value("Ada"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void userWithoutNamesOmitsThemInTheResponse() throws Exception {
		var created = submit(UUID.randomUUID(), "{\"email\":\"bare@example.com\"}").andExpect(status().isOk());
		detail(userId(created)).andExpect(status().isOk())
			.andExpect(jsonPath("$.firstName").doesNotExist())
			.andExpect(jsonPath("$.lastName").doesNotExist())
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void doubleSubmitWithSameKeyReturnsSameUserId() throws Exception {
		var key = UUID.randomUUID();
		assertThat(userId(create(key).andExpect(status().isOk())))
			.isEqualTo(userId(create(key).andExpect(status().isOk())));
	}

	@Test
	void listShowsCreatedUsersAndDropsDeletedOnes() throws Exception {
		var id = userId(create(UUID.randomUUID()));
		var listed = "$.users[?(@.userId == '" + id + "')]";

		mvc.perform(as(get(LIST), false))
			.andExpect(status().isOk())
			.andExpect(jsonPath(listed).isNotEmpty())
			.andExpect(openApi().isValid(SPEC));

		delete(LIST_DELETE, id).andExpect(status().isOk())
			.andExpect(jsonPath("$.refresh").value("PAGE"))
			.andExpect(jsonPath("$.navigation").doesNotExist())
			.andExpect(openApi().isValid(SPEC));
		mvc.perform(as(get(LIST), false)).andExpect(status().isOk()).andExpect(jsonPath(listed).isEmpty());
	}

	@Test
	void listWithoutSessionIs401() throws Exception {
		mvc.perform(get(LIST).cookie(SESSION_COOKIE))
			.andExpect(status().isUnauthorized())
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void pageGetsChangeNothing() throws Exception {
		var id = userId(create(UUID.randomUUID()));
		CORE.reset();
		mvc.perform(as(get(LIST), false)).andExpect(status().isOk());
		detail(id).andExpect(status().isOk());
		assertThat(CORE.authorizations).hasSize(2);
		assertThat(CORE.writes).isEmpty();
	}

	@Test
	void unknownUserIs404Problem() throws Exception {
		detail(UUID.randomUUID()).andExpect(status().isNotFound())
			.andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("application/problem+json")))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void missingOrMalformedUserIdIs400() throws Exception {
		detail("not-a-uuid").andExpect(status().isBadRequest());
		mvc.perform(as(get(DETAIL), false))
			.andExpect(status().isBadRequest())
			.andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("application/problem+json")));
		delete(LIST_DELETE, "not-a-uuid").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("userId"))
			.andExpect(jsonPath("$.errors[0].code").value("uuid"));
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void invalidEmailNamesTheField() throws Exception {
		submit(UUID.randomUUID(), body("not-an-address")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.length()").value(1))
			.andExpect(jsonPath("$.errors[0].field").value("email"))
			.andExpect(jsonPath("$.errors[0].code").value("emailAddress"))
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void unreadableBodyIs400() throws Exception {
		submit(UUID.randomUUID(), "{\"email\":\"a@b\",\"admin\":true}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors").doesNotExist());
		submit(UUID.randomUUID(), "{").andExpect(status().isBadRequest());
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void deleteTwiceSucceeds() throws Exception {
		var id = userId(create(UUID.randomUUID()));
		for (int i = 0; i < 2; i++) {
			delete(DETAIL_DELETE, id).andExpect(status().isOk())
				.andExpect(jsonPath("$.navigation.page").value("user-management"))
				.andExpect(openApi().isValid(SPEC));
		}
		detail(id).andExpect(status().isNotFound());
	}

	@Test
	void deleteUnknownUserIs404() throws Exception {
		delete(LIST_DELETE, UUID.randomUUID()).andExpect(status().isNotFound()).andExpect(openApi().isValid(SPEC));
		delete(DETAIL_DELETE, UUID.randomUUID()).andExpect(status().isNotFound());
	}

	@Test
	void repeatingAfterDeletionIs409WithItsCode() throws Exception {
		var key = UUID.randomUUID();
		delete(LIST_DELETE, userId(create(key))).andExpect(status().isOk());
		create(key).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("userDeleted"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void missingKeyIs400() throws Exception {
		act(SUBMITTED, body("ada@example.com")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.length()").value(1))
			.andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"))
			.andExpect(jsonPath("$.errors[0].code").value("idempotencyKeyMissing"));
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void malformedKeyIs400() throws Exception {
		// UUID.fromString would accept the shortened ones
		for (var malformed : List.of("not-a-uuid", "1-1-1-1-1", "100000001-0-0-0-1")) {
			submit(malformed, body("ada@example.com")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"))
				.andExpect(jsonPath("$.errors[0].code").value("idempotencyKeyInvalid"))
				.andExpect(
						content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(malformed))));
		}
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void upperCaseKeyIsTheSameKey() throws Exception {
		var key = UUID.randomUUID();
		var first = userId(create(key).andExpect(status().isOk()));
		var again = submit(key.toString().toUpperCase(java.util.Locale.ROOT), body("ada@example.com"));
		assertThat(userId(again.andExpect(status().isOk()))).isEqualTo(first);
	}

	@Test
	void reusedKeyIs422() throws Exception {
		var key = UUID.randomUUID();
		create(key).andExpect(status().isOk());
		submit(key, body("other@example.com")).andExpect(status().is(422))
			.andExpect(jsonPath("$.code").value("idempotencyKeyReused"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void requestInProgressIs409() throws Exception {
		CORE.failure = Status.ABORTED;
		create(UUID.randomUUID()).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("requestInProgress"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void registrationIdInTheBodyIs400() throws Exception {
		submit(UUID.randomUUID(), "{\"registrationId\":\"" + UUID.randomUUID() + "\",\"email\":\"a@b\"}")
			.andExpect(status().isBadRequest());
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void coreUnauthenticatedWithLiveSessionIs502() throws Exception {
		CORE.failure = Status.UNAUTHENTICATED;
		mvc.perform(as(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()), false))
			.andExpect(status().isBadGateway())
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void deadlineExceededIs504() throws Exception {
		CORE.delayMillis = 1500; // the deadline is 500 ms in the tests
		mvc.perform(as(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()), false))
			.andExpect(status().isGatewayTimeout())
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void expiredAccessTokenIsRefreshedBeforeTheCall() throws Exception {
		mvc.perform(as(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()), true))
			.andExpect(status().isNotFound());
		assertThat(OIDC.tokenRequests).singleElement().asString().contains("grant_type=refresh_token");
		assertThat(CORE.authorizations).containsExactly("Bearer refreshed-access-token");
	}

	@Test
	void failedRefreshIs401() throws Exception {
		OIDC.rejectRefresh = true;
		mvc.perform(as(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()), true))
			.andExpect(status().isUnauthorized())
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.authorizations).isEmpty();
	}

	@Test
	void noTokenInAnyResponseBodyOrHeader() throws Exception {
		var responses = List.of(create(UUID.randomUUID()).andReturn().getResponse(),
				mvc.perform(as(get(DETAIL).queryParam("userId", UUID.randomUUID().toString()), true))
					.andReturn()
					.getResponse());
		for (var response : responses) {
			var everything = response.getContentAsString()
					+ response.getHeaderNames().stream().map(response::getHeaders).toList();
			assertThat(everything).doesNotContain("access-token", "refresh-", "id-token-value");
		}
	}

	@Test
	void logoutEndsSessionAndRedirectsToKeycloakEndSession() throws Exception {
		var session = session(login(), false);
		mvc.perform(writing(post("/logout")).session(session).with(authentication(login())))
			.andExpect(status().isFound())
			.andExpect(header().string("Location",
					org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.startsWith(OIDC.endSessionEndpoint()),
							org.hamcrest.Matchers.containsString("id_token_hint=id-token-value"),
							org.hamcrest.Matchers.containsString("post_logout_redirect_uri="))));
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void loginStartRedirectsToTheIdentityProvider() throws Exception {
		mvc.perform(get("/oauth2/authorization/keycloak"))
			.andExpect(status().isFound())
			.andExpect(header().string("Location", org.hamcrest.Matchers.startsWith(OIDC.issuer() + "/authorize")));
		assertThat(URI.create(OIDC.issuer()).getPath()).isEqualTo("/realms/test");
	}

}
