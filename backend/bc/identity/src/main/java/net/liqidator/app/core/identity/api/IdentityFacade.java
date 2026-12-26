package net.liqidator.app.core.identity.api;

/**
 * Public interface of the Identity bounded context, which owns the link between an
 * external account and a user, and the first login (BUSINESS/IDENTITY-001, -005). Users
 * owns the profile.
 */
public interface IdentityFacade {

	/**
	 * The bounded context's module name, matching its Spring Modulith module identifier.
	 */
	String name();

	/** How far the registration of this account is. Changes nothing. */
	Registration registration(ExternalLogin login);

	/**
	 * Finishes the first login: creates the user through Users and links the account to
	 * it, if the login has a verified email. Does nothing for an account that is already
	 * linked.
	 *
	 * <p>
	 * Safe to repeat and to call in parallel: one account gets exactly one user. Not one
	 * transaction: Identity saves what it is about to do, Users creates the user in its
	 * own transaction, then Identity saves the link. After an interruption the next call
	 * continues with the saved email, names and date of birth, not with those of its own
	 * login. An account is never matched to a user by email.
	 *
	 * <p>
	 * Fails with the idempotency starter's {@code RequestInProgressException} if a
	 * parallel call is still creating the user after its wait limit, or with
	 * {@link RegistrationBusyException}; repeat the call.
	 * @return the state afterwards
	 * @throws IllegalArgumentException if issuer or subject is missing or too long
	 */
	RegistrationState completeLogin(ExternalLogin login);

	/**
	 * Sends a code to the address the person entered, or a new one, which replaces the
	 * old. The code and the request to send it are saved together; the email itself
	 * follows later, and its failure is not reported here.
	 *
	 * <p>
	 * Repeating it with the same address within a minute sends nothing more. If the login
	 * has a verified email, or the registration is further already, no code is sent and
	 * the state says so.
	 * @return the state afterwards, normally {@link RegistrationState#CODE_SENT}
	 * @throws IllegalArgumentException if this is not an email address
	 * @throws RegistrationRefusedException if it is too soon for another code, or the
	 * daily limit is reached
	 * @throws RegistrationBusyException as above
	 */
	RegistrationState submitEmail(ExternalLogin login, String email);

	/**
	 * Checks the code and, if it is right, creates and links the user as
	 * {@link #completeLogin} does. Safe to repeat with the right code. Every other
	 * attempt counts, also when many arrive at once.
	 * @return the state afterwards
	 * @throws IllegalArgumentException if this is not six digits; not counted
	 * @throws RegistrationRefusedException if the code is wrong, expired or used up
	 * @throws RegistrationBusyException as above
	 */
	RegistrationState submitCode(ExternalLogin login, String code);

}
