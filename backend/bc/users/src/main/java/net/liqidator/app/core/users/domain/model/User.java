package net.liqidator.app.core.users.domain.model;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The user aggregate: an immutable userId (USERS-001) and the profile Users owns
 * (USERS-003).
 *
 * @param dateOfBirth may be null; never before 1900-01-01, and not in the future when the
 * user is registered
 */
public record User(UUID id, String email, String firstName, String lastName, LocalDate dateOfBirth) {

	// Identity's Profile leaves out what is refused here. A stricter rule must reach it
	// first, or registrations that are already saved can never finish.
	private static final LocalDate EARLIEST_DATE_OF_BIRTH = LocalDate.of(1900, 1, 1);

	// Shape only: whether the address exists is proven by verification in Identity
	// (IDENTITY-005).
	private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+");

	public User {
		Objects.requireNonNull(id, "id");
		email = text(email, 254, "email");
		if (email == null || !EMAIL.matcher(email).matches()) {
			throw new IllegalArgumentException("email is missing or not an address");
		}
		firstName = text(firstName, 100, "firstName");
		lastName = text(lastName, 100, "lastName");
		if (dateOfBirth != null && dateOfBirth.isBefore(EARLIEST_DATE_OF_BIRTH)) {
			throw new IllegalArgumentException("dateOfBirth is too early");
		}
	}

	/**
	 * A new user with a new id.
	 * @param today the current date, which the date of birth may not exceed
	 * @throws IllegalArgumentException if a value is not valid
	 */
	public static User register(String email, String firstName, String lastName, LocalDate dateOfBirth,
			LocalDate today) {
		if (dateOfBirth != null && dateOfBirth.isAfter(today)) {
			throw new IllegalArgumentException("dateOfBirth is in the future");
		}
		return new User(UUID.randomUUID(), email, firstName, lastName, dateOfBirth);
	}

	/**
	 * Stripped value, or null when blank. The message never repeats the value: it is
	 * personal data.
	 */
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

	/** Without personal data. */
	@Override
	public String toString() {
		return "User[id=" + id + "]";
	}

}
