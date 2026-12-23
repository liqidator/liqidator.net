package net.liqidator.app.core.identity.domain.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;

/**
 * Port: the links between accounts and users, and the registrations that lead to them.
 */
public interface RegistrationRepository {

	/** The user this account is linked to. */
	Optional<UUID> findUserId(ExternalAccount account);

	Optional<PendingRegistration> findPending(ExternalAccount account);

	/** Returns false, and stores nothing, if the account already has a pending one. */
	boolean insertPending(PendingRegistration registration);

	/**
	 * Links the account and removes the pending registration, both or neither. Does
	 * nothing if a parallel call has already done it.
	 */
	void complete(PendingRegistration registration, UUID userId, Instant now);

	/** Removes a pending registration without linking. */
	void discard(PendingRegistration registration);

}
