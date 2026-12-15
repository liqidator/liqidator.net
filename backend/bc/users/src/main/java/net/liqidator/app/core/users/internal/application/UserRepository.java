package net.liqidator.app.core.users.internal.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.internal.domain.User;

public interface UserRepository {
    /** Stores the user unless the registration already has one; returns the id that is stored. */
    UUID insertOrFind(UUID registrationId, User user);

    /** The user, unless the id is unknown or the user has been deleted. */
    Optional<User> findActive(UUID id);

    /**
     * Marks the user deleted at {@code at}, keeping the first deletion time if it already is. Returns false when no
     * user has this id.
     */
    boolean markDeleted(UUID id, Instant at);
}
