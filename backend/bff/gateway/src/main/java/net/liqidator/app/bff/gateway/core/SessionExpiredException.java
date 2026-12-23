package net.liqidator.app.bff.gateway.core;

/**
 * The session has no usable access token any more (never logged in, or the refresh was
 * refused).
 */
public class SessionExpiredException extends RuntimeException {

	SessionExpiredException(Throwable cause) {
		super("The session has no usable access token", cause);
	}

}
