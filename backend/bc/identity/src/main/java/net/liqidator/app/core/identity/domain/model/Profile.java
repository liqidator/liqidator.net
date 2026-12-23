package net.liqidator.app.core.identity.domain.model;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The email and names a user will be created with. The names are only a first proposal
 * (BUSINESS/USERS-005) and may be null. Whether the email is verified is known by the
 * registration it belongs to.
 */
public record Profile(String email, String firstName, String lastName) {

	// A bare address only. Mail software reads "a.b<c@d>" or "c@d(a)" as c@d: the code
	// would go to another address than the one stored as verified.
	private static final Pattern EMAIL = Pattern.compile("[^@\\s<>()\\[\\],;:\"\\\\]+@[^@\\s<>()\\[\\],;:\"\\\\]+");

	/**
	 * From a login: empty unless the provider vouches for a usable email.
	 */
	public static Optional<Profile> verified(String email, boolean verified, String firstName, String lastName) {
		return verified ? usable(email, firstName, lastName) : Optional.empty();
	}

	/**
	 * With an email the person entered.
	 * @throws IllegalArgumentException if it is not an address
	 */
	public static Profile entered(String email, String firstName, String lastName) {
		return usable(email, firstName, lastName)
			.orElseThrow(() -> new IllegalArgumentException("email is missing or not an address"));
	}

	/**
	 * Takes over what Users accepts. An unusable name is left out instead of blocking the
	 * registration for good.
	 */
	private static Optional<Profile> usable(String email, String firstName, String lastName) {
		return Optional.ofNullable(usable(email, 254))
			.filter(value -> EMAIL.matcher(value).matches())
			.map(value -> new Profile(value, usable(firstName, 100), usable(lastName, 100)));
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
