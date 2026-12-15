package net.liqidator.app.core.users.internal.application;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.UserNotFoundException;
import net.liqidator.app.core.users.UserProfile;
import net.liqidator.app.core.users.UsersFacade;
import net.liqidator.app.core.users.internal.domain.User;
import org.springframework.stereotype.Service;

@Service
class DefaultUsersFacade implements UsersFacade {
    private final UserRepository users;
    private final Clock clock;

    DefaultUsersFacade(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "users";
    }

    @Override
    public UUID register(UUID registrationId, String email, String firstName, String lastName) {
        Objects.requireNonNull(registrationId, "registrationId");
        return users.insertOrFind(registrationId, User.register(email, firstName, lastName));
    }

    @Override
    public Optional<UserProfile> find(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        return users.findActive(userId).map(u -> new UserProfile(u.id(), u.email(), u.firstName(), u.lastName()));
    }

    @Override
    public void delete(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        if (!users.markDeleted(userId, clock.instant())) {
            throw new UserNotFoundException(userId);
        }
    }
}
