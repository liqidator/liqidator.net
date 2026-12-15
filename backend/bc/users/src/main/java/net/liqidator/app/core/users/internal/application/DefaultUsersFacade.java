package net.liqidator.app.core.users.internal.application;

import java.util.Objects;
import java.util.UUID;
import net.liqidator.app.core.users.UsersFacade;
import net.liqidator.app.core.users.internal.domain.User;
import org.springframework.stereotype.Service;

@Service
class DefaultUsersFacade implements UsersFacade {
    private final UserRepository users;

    DefaultUsersFacade(UserRepository users) {
        this.users = users;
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
}
