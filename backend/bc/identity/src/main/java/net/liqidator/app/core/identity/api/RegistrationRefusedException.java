package net.liqidator.app.core.identity.api;

/** A code or a request for one was refused; the person can do something about it. */
public class RegistrationRefusedException extends RuntimeException {

	public enum Reason {

		CODE_WRONG, CODE_EXPIRED,

		/** This code no longer works; a new one is needed. */
		TOO_MANY_ATTEMPTS,

		RESEND_TOO_SOON, TOO_MANY_CODES

	}

	private final Reason reason;

	public RegistrationRefusedException(Reason reason) {
		super(reason.name());
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}

}
