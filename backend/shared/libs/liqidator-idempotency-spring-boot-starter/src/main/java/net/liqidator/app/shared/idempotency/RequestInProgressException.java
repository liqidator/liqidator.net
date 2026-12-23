package net.liqidator.app.shared.idempotency;

/**
 * The first request with this key is still running. Its outcome is not known yet;
 * repeating the call with the same key is safe.
 */
public class RequestInProgressException extends RuntimeException {

	public RequestInProgressException(String operation, Throwable cause) {
		super("a request with this idempotency key is still running for " + operation, cause);
	}

}
