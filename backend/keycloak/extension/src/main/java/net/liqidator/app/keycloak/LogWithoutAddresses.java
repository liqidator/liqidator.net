package net.liqidator.app.keycloak;

import java.util.logging.Logger;

/**
 * Keeps email addresses out of two lines of Keycloak's log (BUSINESS/IDENTITY-005).
 * Everything else that names a person is an event, and the realm neither logs nor stores
 * events.
 */
final class LogWithoutAddresses {

	/** Kept in fields: a logger that nobody holds loses its filter. */
	private static final Logger SERVICES = Logger.getLogger("org.keycloak.services");

	private static final Logger CREDENTIALS = Logger
		.getLogger("org.keycloak.services.resources.account.AccountCredentialResource");

	private LogWithoutAddresses() {
	}

	static void install() {
		// A failed email is logged with the whole error, and the answer of a mail server
		// often repeats the address. The line itself stays.
		SERVICES.setFilter(entry -> {
			if (String.valueOf(entry.getMessage()).startsWith("KC-SERVICES0029")) {
				entry.setThrown(null);
			}
			return true;
		});
		// Only says that an endpoint is deprecated, and who used it.
		CREDENTIALS.setFilter(entry -> !String.valueOf(entry.getMessage()).startsWith("Using deprecated endpoint"));
	}

}
