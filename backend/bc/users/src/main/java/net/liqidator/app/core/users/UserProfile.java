package net.liqidator.app.core.users;

import java.util.UUID;

/**
 * The profile of an existing user, as the Users public API exposes it
 * (BUSINESS/USERS-003).
 */
public record UserProfile(UUID userId, String email, String firstName, String lastName) {
}
