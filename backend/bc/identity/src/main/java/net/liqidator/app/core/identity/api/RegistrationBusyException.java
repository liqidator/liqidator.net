package net.liqidator.app.core.identity.api;

/**
 * Parallel requests for the same account kept getting in each other's way. Nothing is
 * broken; repeat the request.
 */
public class RegistrationBusyException extends RuntimeException {

	public RegistrationBusyException(Throwable cause) {
		super("the registration is being changed by other requests", cause);
	}

}
