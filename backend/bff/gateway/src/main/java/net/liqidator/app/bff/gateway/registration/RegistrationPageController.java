package net.liqidator.app.bff.gateway.registration;

import com.fasterxml.jackson.annotation.JsonInclude;
import net.liqidator.app.bff.gateway.page.ActionStatus;
import net.liqidator.app.bff.gateway.page.Navigation;
import net.liqidator.app.bff.gateway.page.Refresh;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

		NOT_STARTED, EMAIL_REQUIRED, COMPLETING, REGISTERED, USER_DELETED;

		static State of(RegistrationState state) {
			return switch (state) {
				case REGISTRATION_STATE_NOT_STARTED -> NOT_STARTED;
				// shortcut: no form for the code yet, so nobody reaches CODE_SENT here;
				// replace it with a state of its own when the form comes
				case REGISTRATION_STATE_EMAIL_REQUIRED, REGISTRATION_STATE_CODE_SENT -> EMAIL_REQUIRED;
				case REGISTRATION_STATE_COMPLETING -> COMPLETING;
				case REGISTRATION_STATE_REGISTERED -> REGISTERED;
				case REGISTRATION_STATE_USER_DELETED -> USER_DELETED;
				case REGISTRATION_STATE_UNSPECIFIED, UNRECOGNIZED -> throw new UnknownStateException();
			};
		}

	}

	record RegistrationPageResponse(State state) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL) // the contract says absent, not null
	record RegistrationLoginCompletedResponse(ActionStatus status, Refresh refresh, Navigation navigation) {
	}

	@GetMapping
	RegistrationPageResponse page() {
		return new RegistrationPageResponse(State.of(registration.state()));
	}

	@PostMapping("/actions/loginCompleted")
	RegistrationLoginCompletedResponse loginCompleted() {
		if (State.of(registration.completeLogin()) == State.REGISTERED) {
			return new RegistrationLoginCompletedResponse(ActionStatus.COMPLETED, Refresh.NONE,
					new Navigation("user-management", null));
		}
		return new RegistrationLoginCompletedResponse(ActionStatus.COMPLETED, Refresh.PAGE, null);
	}

}
