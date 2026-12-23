package net.liqidator.app.core.users.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsersFacade {

	String name();

	/**
	 * Creates a user and returns its userId. Email is required but not unique; names are
	 * optional. The email is not verified here.
	 *
	 * <p>
	 * Safe to repeat (ARCHITECTURE-016, BUSINESS/IDENTITY-005): the same caller, key and
	 * data return the userId of the first call and change nothing, even if that user has
	 * been deleted since. Keys never expire. Surrounding spaces and an empty name make no
	 * difference. The same key with other data fails with the idempotency starter's
	 * {@code IdempotencyKeyReusedException}. While the first call is still running, a
	 * repetition waits for it, but only up to a limit; then it fails with
	 * {@code RequestInProgressException} and can be repeated.
	 *
	 * <p>
	 * Synchronous. The user and the key are committed together, in one transaction.
	 * @param caller who asks: issuer and subject of the user's token, or the name of the
	 * calling BC
	 * @param idempotencyKey chosen by the caller, one per intended registration
	 * @throws IllegalArgumentException if the email or a name is invalid; the key can
	 * then be used again
	 */
	UUID register(String caller, UUID idempotencyKey, String email, String firstName, String lastName);

	/**
	 * The user's profile, or empty when the id is unknown or the user has been deleted
	 * (BUSINESS/USERS-004).
	 */
	Optional<UserProfile> find(UUID userId);

	/**
	 * The profiles of all users that are not deleted (BUSINESS/USERS-004), ordered by
	 * email.
	 */
	List<UserProfile> list();

	/**
	 * Soft-deletes a user (BUSINESS/USERS-004). Idempotent: deleting an already-deleted
	 * user succeeds and changes nothing, so a caller can safely retry.
	 * @throws UserNotFoundException if no user has this id
	 */
	void delete(UUID userId);

}
