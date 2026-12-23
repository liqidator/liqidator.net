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
	RegistrationState registration(ExternalLogin login);

	/**
	 * Finishes the first login: creates the user through Users and links the account to
	 * it, if the login has a verified email. Does nothing for an account that is already
	 * linked.
	 *
	 * <p>
	 * Safe to repeat and to call in parallel: one account gets exactly one user. Not one
	 * transaction: Identity saves what it is about to do, Users creates the user in its
	 * own transaction, then Identity saves the link. After an interruption the next call
	 * continues with the saved email and names, not with those of its own login. An
	 * account is never matched to a user by email.
	 *
	 * <p>
	 * Fails with the idempotency starter's {@code RequestInProgressException} if a
	 * parallel call is still creating the user after its wait limit; repeat the call.
	 * @return the state afterwards
	 * @throws IllegalArgumentException if issuer or subject is missing or too long
	 */
	RegistrationState completeLogin(ExternalLogin login);

}
