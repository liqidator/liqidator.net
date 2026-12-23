package net.liqidator.app.bff.gateway.registration;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import net.liqidator.app.bff.gateway.page.ActionStatus;
import net.liqidator.app.bff.gateway.page.EmailAddress;
import net.liqidator.app.bff.gateway.page.Navigation;
import net.liqidator.app.bff.gateway.page.Refresh;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The page "registration" of contracts/external/identity-v1.yaml. The work is the core's.
 */
@RestController
@RequestMapping("/api/identity/v1/pages/registration")
class RegistrationPageController {

	private final RegistrationClient registration;

	RegistrationPageController(RegistrationClient registration) {
		this.registration = registration;
	}

	/** The states of the public contract. */
	enum State {

		NOT_STARTED, EMAIL_REQUIRED, CODE_SENT, COMPLETING, REGISTERED, USER_DELETED;

		static State of(RegistrationState state) {
			return switch (state) {
				case REGISTRATION_STATE_NOT_STARTED -> NOT_STARTED;
				case REGISTRATION_STATE_EMAIL_REQUIRED -> EMAIL_REQUIRED;
				case REGISTRATION_STATE_CODE_SENT -> CODE_SENT;
				case REGISTRATION_STATE_COMPLETING -> COMPLETING;
				case REGISTRATION_STATE_REGISTERED -> REGISTERED;
				case REGISTRATION_STATE_USER_DELETED -> USER_DELETED;
				case REGISTRATION_STATE_UNSPECIFIED, UNRECOGNIZED -> throw new UnknownStateException();
			};
		}

	}

	@JsonInclude(JsonInclude.Include.NON_NULL) // the contract says absent, not null
	record RegistrationPageResponse(State state, String email) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record RegistrationLoginCompletedResponse(ActionStatus status, Refresh refresh, Navigation navigation) {
	}

	record RegistrationEmailSubmittedRequest(@NotNull @EmailAddress String email) {
	}

	record RegistrationEmailSubmittedResponse(ActionStatus status, Refresh refresh) {
	}

	record RegistrationCodeSubmittedRequest(
			@NotNull @Pattern(regexp = "[0-9]{6}", message = "must be six digits") String code) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record RegistrationCodeSubmittedResponse(ActionStatus status, Refresh refresh, Navigation navigation) {
	}

	@GetMapping
	RegistrationPageResponse page() {
		var response = registration.registration();
		return new RegistrationPageResponse(State.of(response.getState()),
				response.getEmail().isEmpty() ? null : response.getEmail());
	}

	@PostMapping("/actions/loginCompleted")
	RegistrationLoginCompletedResponse loginCompleted() {
		var next = nextPage(registration.completeLogin());
		return new RegistrationLoginCompletedResponse(ActionStatus.COMPLETED, refresh(next), next);
	}

	@PostMapping("/actions/emailSubmitted")
	@ResponseStatus(HttpStatus.ACCEPTED)
	RegistrationEmailSubmittedResponse emailSubmitted(@Valid @RequestBody RegistrationEmailSubmittedRequest request) {
		registration.submitEmail(request.email());
		return new RegistrationEmailSubmittedResponse(ActionStatus.ACCEPTED, Refresh.PAGE);
	}

	@PostMapping("/actions/codeSubmitted")
	RegistrationCodeSubmittedResponse codeSubmitted(@Valid @RequestBody RegistrationCodeSubmittedRequest request) {
		var next = nextPage(registration.submitCode(request.code()));
		return new RegistrationCodeSubmittedResponse(ActionStatus.COMPLETED, refresh(next), next);
	}

	/** Null if the person is not registered yet: the reloaded page then says why. */
	private static Navigation nextPage(RegistrationState state) {
		return State.of(state) == State.REGISTERED ? new Navigation("user-management", null) : null;
	}

	private static Refresh refresh(Navigation next) {
		return next == null ? Refresh.PAGE : Refresh.NONE;
	}

}
