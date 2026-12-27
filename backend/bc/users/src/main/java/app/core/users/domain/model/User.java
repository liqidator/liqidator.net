package app.core.users.domain.model;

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

	// The Keycloak extension and the realm file repeat these limits and the earliest date
	// for their form (TECHNOLOGY-027); change them together.
	public static final int MAX_EMAIL_LENGTH = 254;

	public static final int MAX_NAME_LENGTH = 100;

	// Identity asks what is usable before it saves a registration. A stricter rule would
	// stop those it has saved already.
	private static final LocalDate EARLIEST_DATE_OF_BIRTH = LocalDate.of(1900, 1, 1);

	// Shape only: whether the address exists is proven by verification in Identity
	// (IDENTITY-005).
	private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+");

	public User {
		Objects.requireNonNull(id, "id");
		email = text(email, MAX_EMAIL_LENGTH, "email");
		if (email == null || !EMAIL.matcher(email).matches()) {
			throw new IllegalArgumentException("email is missing or not an address");
		}
		firstName = text(firstName, MAX_NAME_LENGTH, "firstName");
		lastName = text(lastName, MAX_NAME_LENGTH, "lastName");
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

	/** The email a user may have, stripped, or null if this is not one. */
	public static String usableEmail(String value) {
		var email = usable(value, MAX_EMAIL_LENGTH);
		return (email != null && EMAIL.matcher(email).matches()) ? email : null;
	}

	/** The name a user may have, stripped, or null if this is not one. */
	public static String usableName(String value) {
		return usable(value, MAX_NAME_LENGTH);
	}

	/** The date itself, or null if no user registered today may have it. */
	public static LocalDate usableDateOfBirth(LocalDate value, LocalDate today) {
		return (value == null || value.isBefore(EARLIEST_DATE_OF_BIRTH) || value.isAfter(today)) ? null : value;
	}

	private static String usable(String value, int maxLength) {
		if (value == null || value.isBlank()) {
			return null;
		}
		var stripped = value.strip();
		return (stripped.length() > maxLength || stripped.chars().anyMatch(Character::isISOControl)) ? null : stripped;
	}

	/**
	 * Stripped value, or null when blank. The message never repeats the value: it is
	 * personal data.
	 */
	private static String text(String value, int maxLength, String field) {
		var usable = usable(value, maxLength);
		if (usable == null && value != null && !value.isBlank()) {
			throw new IllegalArgumentException(field + " is too long or contains control characters");
		}
		return usable;
	}

	/** Without personal data. */
	@Override
	public String toString() {
		return "User[id=" + id + "]";
	}

}
