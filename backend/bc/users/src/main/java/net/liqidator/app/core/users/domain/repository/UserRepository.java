package net.liqidator.app.core.users.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.domain.model.User;

/**
 * Port: how the application stores and loads users. Implemented in
 * {@code infrastructure.persistence.jpa}; speaks only domain and JDK types.
 */
public interface UserRepository {

	/**
	 * Stores the user unless the registration already has one; returns the id that is
	 * stored.
	 */
	UUID insertOrFind(UUID registrationId, User user);

	/** The user, unless the id is unknown or the user has been deleted. */
	Optional<User> findActive(UUID id);

	/** All users that are not deleted, ordered by email. */
	// shortcut: no paging; add it before the list outgrows one gRPC message (4 MB)
	List<User> findAllActive();

	/**
	 * Marks the user deleted at {@code at}, keeping the first deletion time if it already
	 * is. Returns false when no user has this id.
	 */
	boolean markDeleted(UUID id, Instant at);

}
