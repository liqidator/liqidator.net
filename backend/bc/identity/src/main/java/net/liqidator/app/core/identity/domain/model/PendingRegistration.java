package net.liqidator.app.core.identity.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A user is about to be created for an account. Saved before Users is called, so that an
 * interrupted registration continues with the same key and the same data and cannot
 * create a second user (ARCHITECTURE-016). There is at most one per account. It ends when
 * the account is linked.
 *
 * @param idempotencyKey the key for Users, the same for every attempt
 */
public record PendingRegistration(UUID id, ExternalAccount account, UUID idempotencyKey, VerifiedProfile profile,
		Instant createdAt) {

	public static PendingRegistration start(ExternalAccount account, VerifiedProfile profile, Instant now) {
		return new PendingRegistration(UUID.randomUUID(), account, UUID.randomUUID(), profile, now);
	}

}
