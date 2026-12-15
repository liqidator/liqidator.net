package net.liqidator.app.core.users.internal.application;

import java.util.UUID;
import net.liqidator.app.core.users.internal.domain.User;

public interface UserRepository {
    /** Stores the user unless the registration already has one; returns the id that is stored. */
    UUID insertOrFind(UUID registrationId, User user);
}
