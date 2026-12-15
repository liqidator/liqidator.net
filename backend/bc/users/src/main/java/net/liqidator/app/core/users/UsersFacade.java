package net.liqidator.app.core.users;

import java.util.UUID;

public interface UsersFacade {
    String name();

    /**
     * Creates a user and returns its userId. Idempotent per {@code registrationId}: a repeated call returns the
     * userId of the first one and changes nothing, so a caller can safely retry (BUSINESS/IDENTITY-005).
     * Email is required but not unique; names are optional. The email is not verified here.
     *
     * @throws IllegalArgumentException if the email or a name is invalid
     */
    UUID register(UUID registrationId, String email, String firstName, String lastName);
}
