package net.liqidator.app.core.identity.domain.model;

import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The email, names and date of birth a user will be created with. All but the email are
 * only a first proposal (BUSINESS/USERS-005) and may be null. Whether the email is
 * verified is known by the registration it belongs to.
 */
public record Profile(String email, String firstName, String lastName, LocalDate dateOfBirth) {

	private static final LocalDate EARLIEST_DATE_OF_BIRTH = LocalDate.of(1900, 1, 1);

	// A bare address only. Mail software reads "a.b<c@d>" or "c@d(a)" as c@d: the code
	// would go to another address than the one stored as verified.
	private static final Pattern EMAIL = Pattern.compile("[^@\\s<>()\\[\\],;:\"\\\\]+@[^@\\s<>()\\[\\],;:\"\\\\]+");

	/**
	 * From a login: empty unless the provider vouches for a usable email.
	 */
	public static Optional<Profile> verified(String email, boolean verified, String firstName, String lastName,
			LocalDate dateOfBirth, LocalDate today) {
		return verified ? usable(email, firstName, lastName, dateOfBirth, today) : Optional.empty();
	}

	/**
	 * With an email the person entered.
	 * @throws IllegalArgumentException if it is not an address
	 */
	public static Profile entered(String email, String firstName, String lastName, LocalDate dateOfBirth,
			LocalDate today) {
		return usable(email, firstName, lastName, dateOfBirth, today)
			.orElseThrow(() -> new IllegalArgumentException("email is missing or not an address"));
	}

	/**
	 * Takes over what Users accepts. An unusable name or date of birth is left out
	 * instead of blocking the registration for good.
	 */
	private static Optional<Profile> usable(String email, String firstName, String lastName, LocalDate dateOfBirth,
			LocalDate today) {
		return Optional.ofNullable(usable(email, 254))
			.filter(value -> EMAIL.matcher(value).matches())
			.map(value -> new Profile(value, usable(firstName, 100), usable(lastName, 100),
					usable(dateOfBirth, today)));
	}

	private static LocalDate usable(LocalDate dateOfBirth, LocalDate today) {
		return (dateOfBirth == null || dateOfBirth.isBefore(EARLIEST_DATE_OF_BIRTH) || dateOfBirth.isAfter(today))
				? null : dateOfBirth;
	}

	private static String usable(String value, int maxLength) {
		if (value == null || value.isBlank()) {
			return null;
		}
		var stripped = value.strip();
		return (stripped.length() > maxLength || stripped.chars().anyMatch(Character::isISOControl)) ? null : stripped;
	}

	/** Without personal data. */
	@Override
	public String toString() {
		return "Profile[***]";
	}

}
