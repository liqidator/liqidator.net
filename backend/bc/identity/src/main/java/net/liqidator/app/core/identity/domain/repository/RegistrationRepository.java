package net.liqidator.app.core.identity.domain.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;

/**
 * Port: the links between accounts and users, and the registrations that lead to them.
 * Methods that throw {@code ConcurrentRegistrationException} have then changed nothing.
 */
public interface RegistrationRepository {

	/** The user this account is linked to. */
	Optional<UUID> findUserId(ExternalAccount account);

	Optional<PendingRegistration> findPending(ExternalAccount account);

	/**
	 * Saves the first registration of an account.
	 * @throws net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException
	 * if the account has one already, or is linked
	 */
	void insertPending(PendingRegistration registration);

	/**
	 * Saves a registration with a new code.
	 * @throws net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException
	 * if it was changed since it was read
	 */
	void replaceCode(PendingRegistration registration);

	/**
	 * Counts one attempt for the code of this registration before it is checked, so that
	 * parallel attempts cannot exceed the limit.
	 * @throws net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException
	 * if the code is used up or replaced
	 */
	void countAttempt(PendingRegistration registration);

	/**
	 * Saves that the email is verified.
	 * @param before the registration with the code it was read with
	 * @throws net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException
	 * if that code was replaced or the email is verified already
	 */
	void markVerified(PendingRegistration before, PendingRegistration verified);

	/**
	 * Links the account and removes the pending registration, both or neither. Does
	 * nothing if a parallel call has already done it.
	 */
	void complete(PendingRegistration registration, UUID userId, Instant now);

}
