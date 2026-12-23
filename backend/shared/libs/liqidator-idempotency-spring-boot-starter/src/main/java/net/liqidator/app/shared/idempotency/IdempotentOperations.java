package net.liqidator.app.shared.idempotency;

import java.util.function.Supplier;

/**
 * Runs an operation of one BC at most once per caller, operation name and key
 * (ARCHITECTURE-016). Each BC has its own instance, created with
 * {@link IdempotentOperationsFactory}.
 */
public interface IdempotentOperations {

	/**
	 * Runs the operation and stores its result together with the key, in one transaction
	 * of the BC. A repeated request gets the stored result and does not run the operation
	 * again. If the operation throws, nothing is stored and the key can be used again.
	 *
	 * <p>
	 * The operation must change only this BC's database: a call to another system would
	 * not be undone by a rollback.
	 * @param operation returns what is needed to repeat the answer, such as an id. No
	 * personal data; never null.
	 * @throws IdempotencyKeyReusedException if the key belongs to a request with another
	 * fingerprint
	 * @throws RequestInProgressException if the first request with this key is still
	 * running when the wait limit ends; repeating the request is safe
	 */
	String execute(IdempotentRequest request, Supplier<String> operation);

}
