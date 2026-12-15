package net.liqidator.app.core.users;

import java.util.UUID;

/** No user has this id. The message holds the id only: it is not personal data. */
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(UUID userId) {
        super("no user " + userId);
    }
}
