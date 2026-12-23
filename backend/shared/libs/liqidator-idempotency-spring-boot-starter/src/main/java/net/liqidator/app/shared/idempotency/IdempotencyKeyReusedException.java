package net.liqidator.app.shared.idempotency;

/**
 * The key already belongs to a request with other values. Repeating the call cannot
 * succeed; a new request needs a new key.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

	public IdempotencyKeyReusedException(String operation) {
		super("idempotency key was already used for a different request of " + operation);
	}

}
