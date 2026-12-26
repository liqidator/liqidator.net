package net.liqidator.app.bff;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.grpc.Status;
import java.nio.file.Path;
import net.liqidator.app.contracts.identity.v1.RegistrationRefusal;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationApiTest extends BffTestSupport {

	private static final String SPEC = Path.of("../../../contracts/external/identity-v1.yaml").toUri().toString();

	private static final String PAGE = "/api/identity/v1/pages/registration";

	private static final String LOGIN_COMPLETED = PAGE + "/actions/loginCompleted";

	private static final String EMAIL_SUBMITTED = PAGE + "/actions/emailSubmitted";

	private static final String CODE_SUBMITTED = PAGE + "/actions/codeSubmitted";

	@Autowired
	MockMvc mvc;

	@Autowired
	ClientRegistrationRepository registrations;

	@BeforeEach
	void reset() {
		CORE.reset();
		OIDC.reset();
	}

	@ParameterizedTest
	@EnumSource(mode = EnumSource.Mode.EXCLUDE, names = { "REGISTRATION_STATE_UNSPECIFIED", "UNRECOGNIZED" })
	void thePageShowsEveryStateAndChangesNothing(RegistrationState state) throws Exception {
		CORE.registration = state;

		page().andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value(state.name().substring("REGISTRATION_STATE_".length())))
			.andExpect(jsonPath("$.email").doesNotExist())
			.andExpect(openApi().isValid(SPEC));

		assertThat(CORE.writes).isEmpty();
		assertThat(CORE.authorizations).containsExactly("Bearer access-token");
	}

	@Test
	void accountSecurityIsAPageOfTheIdentityProvider() throws Exception {
		mvc.perform(as(get("/api/identity/v1/pages/account-security"), registrations, false))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.url").value(OIDC.issuer() + "/account/account-security/signing-in"))
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void accountSecurityNeedsASession() throws Exception {
		mvc.perform(get("/api/identity/v1/pages/account-security")).andExpect(status().isUnauthorized());
	}

	@Test
	void aFinishedLoginNamesTheNextPage() throws Exception {
		loginCompleted().andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("COMPLETED"))
			.andExpect(jsonPath("$.refresh").value("NONE"))
			.andExpect(jsonPath("$.navigation.page").value("user-management"))
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.writes).containsExactly("completeLogin");
	}

	@ParameterizedTest
	@EnumSource(names = { "REGISTRATION_STATE_EMAIL_REQUIRED", "REGISTRATION_STATE_USER_DELETED" })
	void anUnfinishedLoginReloadsThePage(RegistrationState state) throws Exception {
		CORE.afterLogin = state;

		loginCompleted().andExpect(status().isOk())
			.andExpect(jsonPath("$.refresh").value("PAGE"))
			.andExpect(jsonPath("$.navigation").doesNotExist())
			.andExpect(openApi().isValid(SPEC));
	}

	@ParameterizedTest
	@CsvSource({ "ABORTED, 409, requestInProgress", "DEADLINE_EXCEEDED, 504,", "UNAVAILABLE, 502,",
			"UNAUTHENTICATED, 502,", "INVALID_ARGUMENT, 502," })
	void failuresOfTheCore(Status.Code code, int http, String problemCode) throws Exception {
		CORE.failure = code.toStatus();

		var result = loginCompleted().andExpect(status().is(http)).andExpect(openApi().isValid(SPEC));

		result
			.andExpect(problemCode == null ? jsonPath("$.code").doesNotExist() : jsonPath("$.code").value(problemCode));
	}

	@Test
	void thePageHasTheAddressForTheForm() throws Exception {
		CORE.registration = RegistrationState.REGISTRATION_STATE_CODE_SENT;
		CORE.registrationEmail = "ada@example.com";

		page().andExpect(jsonPath("$.email").value("ada@example.com")).andExpect(openApi().isValid(SPEC));
	}

	@Test
	void aSubmittedEmailIsAccepted() throws Exception {
		submit(EMAIL_SUBMITTED, "{\"email\":\"ada@example.com\"}").andExpect(status().isAccepted())
			.andExpect(jsonPath("$.status").value("ACCEPTED"))
			.andExpect(jsonPath("$.refresh").value("PAGE"))
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.writes).containsExactly("submitEmail ada@example.com");
	}

	@Test
	void theRightCodeNamesTheNextPage() throws Exception {
		submit(CODE_SUBMITTED, "{\"code\":\"012345\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("COMPLETED"))
			.andExpect(jsonPath("$.refresh").value("NONE"))
			.andExpect(jsonPath("$.navigation.page").value("user-management"))
			.andExpect(openApi().isValid(SPEC));
		assertThat(CORE.writes).containsExactly("submitCode 012345");
	}

	@Test
	void aCodeThatWasNeverAskedForReloadsThePage() throws Exception {
		CORE.afterLogin = RegistrationState.REGISTRATION_STATE_EMAIL_REQUIRED;

		submit(CODE_SUBMITTED, "{\"code\":\"012345\"}").andExpect(jsonPath("$.refresh").value("PAGE"))
			.andExpect(jsonPath("$.navigation").doesNotExist())
			.andExpect(openApi().isValid(SPEC));
	}

	@ParameterizedTest
	@CsvSource({ "CODE_WRONG, 409, codeWrong", "CODE_EXPIRED, 409, codeExpired",
			"TOO_MANY_ATTEMPTS, 409, tooManyAttempts", "RESEND_TOO_SOON, 409, resendTooSoon",
			"TOO_MANY_CODES, 409, tooManyCodes" })
	void aRefusalIsABusinessError(String refusal, int http, String problemCode) throws Exception {
		CORE.refusal = RegistrationRefusal.valueOf("REGISTRATION_REFUSAL_" + refusal);

		for (var action : new String[][] { { EMAIL_SUBMITTED, "{\"email\":\"ada@example.com\"}" },
				{ CODE_SUBMITTED, "{\"code\":\"012345\"}" } }) {
			submit(action[0], action[1]).andExpect(status().is(http))
				.andExpect(jsonPath("$.code").value(problemCode))
				.andExpect(openApi().isValid(SPEC));
		}
	}

	// Without the validator of the contract: it would refuse these requests itself.
	@Test
	void invalidInputNeverReachesTheCoreAndIsNotRepeated() throws Exception {
		for (var action : new String[][] { { EMAIL_SUBMITTED, "{\"email\":\"secret\"}", "emailAddress" },
				{ EMAIL_SUBMITTED, "{}", "notNull" }, { CODE_SUBMITTED, "{\"code\":\"secret\"}", "pattern" },
				{ CODE_SUBMITTED, "{}", "notNull" } }) {
			var body = submit(action[0], action[1]).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].code").value(action[2]))
				.andReturn()
				.getResponse()
				.getContentAsString();
			assertThat(body).doesNotContain("secret");
		}
		submit(EMAIL_SUBMITTED, "{").andExpect(status().isBadRequest());
		assertThat(CORE.writes).isEmpty();
	}

	@Test
	void anAddressOnlyTheCoreRejectsIs400() throws Exception {
		CORE.failure = Status.INVALID_ARGUMENT;

		submit(EMAIL_SUBMITTED, "{\"email\":\"a<b@example.com>\"}").andExpect(status().isBadRequest())
			.andExpect(openApi().isValid(SPEC));
	}

	@Test
	void aStateThisBffDoesNotKnowIs502() throws Exception {
		CORE.registration = RegistrationState.REGISTRATION_STATE_UNSPECIFIED;

		page().andExpect(status().isBadGateway()).andExpect(openApi().isValid(SPEC));
	}

	@Test
	void sessionAndCsrfAreRequired() throws Exception {
		mvc.perform(get(PAGE)).andExpect(status().isUnauthorized());
		mvc.perform(as(post(LOGIN_COMPLETED), registrations, false)).andExpect(status().isForbidden());
		for (var action : new String[] { EMAIL_SUBMITTED, CODE_SUBMITTED }) {
			mvc.perform(as(post(action), registrations, false)).andExpect(status().isForbidden());
			mvc.perform(writing(post(action))).andExpect(status().isUnauthorized());
		}
		OIDC.rejectRefresh = true;
		mvc.perform(as(get(PAGE), registrations, true)).andExpect(status().isUnauthorized());
		assertThat(CORE.authorizations).isEmpty();
	}

	private ResultActions page() throws Exception {
		return mvc.perform(as(get(PAGE), registrations, false));
	}

	private ResultActions submit(String action, String json) throws Exception {
		return mvc.perform(
				as(writing(post(action)), registrations, false).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions loginCompleted() throws Exception {
		return mvc.perform(as(writing(post(LOGIN_COMPLETED)), registrations, false));
	}

}
