package app.core.users.api;

import java.time.LocalDate;

/**
 * Values somebody proposes for a new user (BUSINESS/USERS-005). Every one may be null.
 */
public record ProposedProfile(String email, String firstName, String lastName, LocalDate dateOfBirth) {

	/** Without personal data. */
	@Override
	public String toString() {
		return "ProposedProfile[***]";
	}

}
