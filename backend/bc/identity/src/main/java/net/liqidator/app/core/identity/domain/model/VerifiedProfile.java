package net.liqidator.app.core.identity.domain.model;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The email and names a user is created with. The email has been verified, by the
 * provider or by us. The names are only a first proposal (BUSINESS/USERS-005) and may be
 * null.
 */
public record VerifiedProfile(String email, String firstName, String lastName) {

	private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+");

	/**
	 * Takes over what Users accepts. An unusable name is left out instead of blocking the
	 * registration for good; an unusable or unverified email gives an empty result.
	 */
	public static Optional<VerifiedProfile> of(String email, boolean verified, String firstName, String lastName) {
		var usable = usable(email, 254);
		if (!verified || usable == null || !EMAIL.matcher(usable).matches()) {
			return Optional.empty();
		}
		return Optional.of(new VerifiedProfile(usable, usable(firstName, 100), usable(lastName, 100)));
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
		return "VerifiedProfile[***]";
	}

}
