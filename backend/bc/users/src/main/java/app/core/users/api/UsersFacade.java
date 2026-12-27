package app.core.users.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsersFacade {

	String name();

	/**
	 * Creates a user and returns its userId. Email is required but not unique; names and
	 * date of birth are optional. The email is not verified here.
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
	 * @param dateOfBirth may be null; not before 1900-01-01 and not in the future (UTC)
	 * (BUSINESS/USERS-003). It is stored only: no profile returned here contains it
	 * @throws IllegalArgumentException if the email, a name or the date of birth is
	 * invalid; the key can then be used again
	 */
	UUID register(String caller, UUID idempotencyKey, String email, String firstName, String lastName,
			LocalDate dateOfBirth);

	/**
	 * What {@link #register} would take of these values today: usable ones without
	 * surrounding spaces, and null for every other. For callers that must not fail
	 * because of a bad name or date. Reads and changes nothing.
	 */
	ProposedProfile usable(ProposedProfile proposed);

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
