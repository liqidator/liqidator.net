package net.liqidator.app.bff.gateway.registration;

/** The core answered with a state this BFF does not know; it is newer than the BFF. */
class UnknownStateException extends RuntimeException {

	UnknownStateException() {
		super("unknown registration state");
	}

}
