package net.liqidator.app.core.users.internal.domain;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** The user aggregate: an immutable userId (USERS-001) and the profile Users owns (USERS-003). */
public record User(UUID id, String email, String firstName, String lastName) {
    // Shape only: whether the address exists is proven by verification in Identity (IDENTITY-005).
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+");

    public User {
        Objects.requireNonNull(id, "id");
        email = text(email, 254, "email");
        if (email == null || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("email is missing or not an address");
        }
        firstName = text(firstName, 100, "firstName");
        lastName = text(lastName, 100, "lastName");
    }

    public static User register(String email, String firstName, String lastName) {
        return new User(UUID.randomUUID(), email, firstName, lastName);
    }

    /** Stripped value, or null when blank. The message never repeats the value: it is personal data. */
    private static String text(String value, int maxLength, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        var stripped = value.strip();
        if (stripped.length() > maxLength || stripped.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " is too long or contains control characters");
        }
        return stripped;
    }
}
