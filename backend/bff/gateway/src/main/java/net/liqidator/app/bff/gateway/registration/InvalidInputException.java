package net.liqidator.app.bff.gateway.registration;

/** The core rejected what the person entered. */
class InvalidInputException extends RuntimeException {

	InvalidInputException() {
		super("the core rejected the input");
	}

}
