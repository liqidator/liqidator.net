package net.liqidator.app.bff.gateway.registration;

import net.liqidator.app.contracts.identity.v1.RegistrationRefusal;

/** The core refused a code or a request for one. */
class RefusedException extends RuntimeException {

	private final RegistrationRefusal reason;

	RefusedException(RegistrationRefusal reason) {
		super(reason.name());
		this.reason = reason;
	}

	RegistrationRefusal reason() {
		return reason;
	}

}
