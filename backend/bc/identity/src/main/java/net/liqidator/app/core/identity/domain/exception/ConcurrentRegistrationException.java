package net.liqidator.app.core.identity.domain.exception;

/** Another request changed this registration first. Read it again and decide anew. */
public class ConcurrentRegistrationException extends RuntimeException {

	public ConcurrentRegistrationException() {
		super("the registration was changed by another request");
	}

}
