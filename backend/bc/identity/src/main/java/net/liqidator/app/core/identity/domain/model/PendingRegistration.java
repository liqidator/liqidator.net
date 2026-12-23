package net.liqidator.app.core.identity.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A user is about to be created for an account. There is at most one per account, and it
 * ends when the account is linked.
 *
 * <p>
 * First it may wait for a code that verifies the entered email ({@code sentCode} is set).
 * Once verified, it is saved before Users is called, so that an interrupted registration
 * continues with the same key and the same data and cannot create a second user
 * (ARCHITECTURE-016). It never goes back to unverified.
 *
 * @param idempotencyKey the key for Users, the same for every attempt
 * @param sentCode null once the email is verified
 * @param version changes with every change of the stored registration
 */
public record PendingRegistration(UUID id, ExternalAccount account, UUID idempotencyKey, Profile profile,
		SentCode sentCode, Instant createdAt, long version) {

	public static PendingRegistration verified(ExternalAccount account, Profile profile, Instant now) {
		return new PendingRegistration(UUID.randomUUID(), account, UUID.randomUUID(), profile, null, now, 0);
	}

	public static PendingRegistration awaiting(VerificationCode code, ExternalAccount account, Profile profile,
			Instant now) {
		var id = UUID.randomUUID();
		return new PendingRegistration(id, account, UUID.randomUUID(), profile, SentCode.first(code.hashFor(id), now),
				now, 0);
	}

	public boolean isVerified() {
		return sentCode == null;
	}

	/** Replaces the code, and the address with it. */
	public PendingRegistration awaitingNext(VerificationCode code, Profile newProfile, Instant now) {
		return new PendingRegistration(id, account, idempotencyKey, newProfile, sentCode.next(code.hashFor(id), now),
				createdAt, version);
	}

	public PendingRegistration verifiedAs(Profile verifiedProfile) {
		return new PendingRegistration(id, account, idempotencyKey, verifiedProfile, null, createdAt, version);
	}

}
