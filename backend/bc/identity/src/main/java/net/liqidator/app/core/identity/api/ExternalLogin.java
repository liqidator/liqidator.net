package net.liqidator.app.core.identity.api;

/**
 * What the identity provider says about a person who has logged in, taken from a
 * validated token.
 *
 * @param issuer together with the subject identifies the account (BUSINESS/IDENTITY-006)
 * @param email may be missing
 * @param emailVerified whether the provider vouches for the email
 * @param firstName may be missing
 * @param lastName may be missing
 */
public record ExternalLogin(String issuer, String subject, String email, boolean emailVerified, String firstName,
		String lastName) {

	/** Without personal data. */
	@Override
	public String toString() {
		return "ExternalLogin[emailVerified=" + emailVerified + "]";
	}

}
