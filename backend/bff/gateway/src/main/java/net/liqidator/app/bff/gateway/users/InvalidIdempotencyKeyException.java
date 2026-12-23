package net.liqidator.app.bff.gateway.users;

/** The Idempotency-Key header is not a UUID. The message never repeats what was sent. */
class InvalidIdempotencyKeyException extends RuntimeException {

	InvalidIdempotencyKeyException() {
		super("the idempotency key is not a UUID");
	}

}
