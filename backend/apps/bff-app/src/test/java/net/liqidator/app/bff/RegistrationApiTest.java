package net.liqidator.app.bff;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.grpc.Status;
import java.nio.file.Path;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationApiTest extends BffTestSupport {

	private static final String SPEC = Path.of("../../../contracts/external/identity-v1.yaml").toUri().toString();

	private static final String PAGE = "/api/identity/v1/pages/registration";

	private static final String LOGIN_COMPLETED = PAGE + "/actions/loginCompleted";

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
	@EnumSource(mode = EnumSource.Mode.EXCLUDE,
			names = { "REGISTRATION_STATE_UNSPECIFIED", "REGISTRATION_STATE_CODE_SENT", "UNRECOGNIZED" })
	void thePageShowsEveryStateAndChangesNothing(RegistrationState state) throws Exception {
		CORE.registration = state;

		page().andExpect(status().isOk())
			.andExpect(jsonPath("$.state").value(state.name().substring("REGISTRATION_STATE_".length())))
			.andExpect(openApi().isValid(SPEC));

		assertThat(CORE.writes).isEmpty();
		assertThat(CORE.authorizations).containsExactly("Bearer access-token");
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
			"UNAUTHENTICATED, 502," })
	void failuresOfTheCore(Status.Code code, int http, String problemCode) throws Exception {
		CORE.failure = code.toStatus();

		var result = loginCompleted().andExpect(status().is(http)).andExpect(openApi().isValid(SPEC));

		result
			.andExpect(problemCode == null ? jsonPath("$.code").doesNotExist() : jsonPath("$.code").value(problemCode));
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
		OIDC.rejectRefresh = true;
		mvc.perform(as(get(PAGE), registrations, true)).andExpect(status().isUnauthorized());
		assertThat(CORE.authorizations).isEmpty();
	}

	private ResultActions page() throws Exception {
		return mvc.perform(as(get(PAGE), registrations, false));
	}

	private ResultActions loginCompleted() throws Exception {
		return mvc.perform(as(writing(post(LOGIN_COMPLETED)), registrations, false));
	}

}
