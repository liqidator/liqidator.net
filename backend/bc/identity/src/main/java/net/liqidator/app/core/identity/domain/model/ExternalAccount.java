package net.liqidator.app.core.identity.domain.model;

/**
 * An account at the identity provider. Issuer and subject together are its identity; both
 * are compared exactly as the provider sends them.
 */
public record ExternalAccount(String issuer, String subject) {

	private static final int MAX_LENGTH = 255;

	public ExternalAccount {
		require(issuer, "issuer");
		require(subject, "subject");
	}

	private static void require(String value, String field) {
		if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
			throw new IllegalArgumentException(field + " is missing or too long");
		}
	}

}
