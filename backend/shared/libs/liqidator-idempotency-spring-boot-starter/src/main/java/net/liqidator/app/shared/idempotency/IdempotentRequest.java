package net.liqidator.app.shared.idempotency;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifies one request. Caller, operation and key together are unique; the fingerprint
 * tells a repetition from a different request that reuses the key. No component may be
 * null.
 *
 * @param caller who asks: issuer and subject of the validated token, or the name of the
 * calling BC. At most 512 characters.
 * @param operation stable name of the operation, for example {@code users.register}. At
 * most 100 characters.
 * @param key chosen by the caller, one per intended action
 * @param fingerprint see {@link Fingerprint}
 */
public record IdempotentRequest(String caller, String operation, UUID key, String fingerprint) {

	public IdempotentRequest {
		Objects.requireNonNull(caller, "caller");
		Objects.requireNonNull(operation, "operation");
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(fingerprint, "fingerprint");
	}

}
