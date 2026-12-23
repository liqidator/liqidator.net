package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import jakarta.persistence.Embeddable;

import net.liqidator.app.core.identity.domain.model.ExternalAccount;

/** Primary key of {@code identity.external_account}. */
@Embeddable
record ExternalAccountId(String issuer, String subject) {

	static ExternalAccountId of(ExternalAccount account) {
		return new ExternalAccountId(account.issuer(), account.subject());
	}

}
