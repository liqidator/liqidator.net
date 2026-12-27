package app.core.identity.domain.model;

import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The email, names and date of birth a user will be created with. All but the email are
 * only a first proposal (BUSINESS/USERS-005) and may be null. Whether the email is
 * verified is known by the registration it belongs to.
 */
public record Profile(String email, String firstName, String lastName, LocalDate dateOfBirth) {

	// A bare address only. Mail software reads "a.b<c@d>" or "c@d(a)" as c@d: the code
	// would go to another address than the one stored as verified.
	private static final Pattern EMAIL = Pattern.compile("[^@\\s<>()\\[\\],;:\"\\\\]+@[^@\\s<>()\\[\\],;:\"\\\\]+");

	/**
	 * Empty unless the email is an address that a code can be sent to. The other values
	 * are taken as they are: Users has said what is usable.
	 */
	public static Optional<Profile> of(String email, String firstName, String lastName, LocalDate dateOfBirth) {
		return Optional.ofNullable(email)
			.filter(value -> EMAIL.matcher(value).matches())
			.map(value -> new Profile(value, firstName, lastName, dateOfBirth));
	}

	/** Without personal data. */
	@Override
	public String toString() {
		return "Profile[***]";
	}

}
