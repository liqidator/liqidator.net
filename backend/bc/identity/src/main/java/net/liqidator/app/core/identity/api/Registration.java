package net.liqidator.app.core.identity.api;

/**
 * What a person sees of their registration.
 *
 * @param email to fill the form: the address the code went to, or the unverified one of
 * the login; null if there is none or it is no longer needed
 */
public record Registration(RegistrationState state, String email) {

	/** Without personal data. */
	@Override
	public String toString() {
		return "Registration[state=" + state + "]";
	}

}
