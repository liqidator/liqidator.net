package net.liqidator.app.core.users.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsersFacade {

	String name();

	/**
	 * Creates a user and returns its userId. Idempotent per {@code registrationId}: a
	 * repeated call returns the userId of the first one and changes nothing, so a caller
	 * can safely retry (BUSINESS/IDENTITY-005). Email is required but not unique; names
	 * are optional. The email is not verified here.
	 * @throws IllegalArgumentException if the email or a name is invalid
	 */
	UUID register(UUID registrationId, String email, String firstName, String lastName);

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
