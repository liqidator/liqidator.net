package net.liqidator.app.core.identity.api;

/** How far the registration of an external account is (BUSINESS/IDENTITY-005). */
public enum RegistrationState {

	/** A first login that {@link IdentityFacade#completeLogin} can finish. */
	NOT_STARTED,

	/** The login has no verified email, so no user can be created yet. */
	EMAIL_REQUIRED,

	/** A code was sent to the address the person entered. */
	CODE_SENT,

	/** Interrupted; {@link IdentityFacade#completeLogin} continues. */
	COMPLETING,

	/** The account is linked to a user. */
	REGISTERED,

	/** The linked user was deleted. A login does not create a new one. */
	USER_DELETED

}
