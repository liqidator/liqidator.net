package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The persistence adapter of the Identity BC. */
@Repository
class RegistrationRepositoryAdapter implements RegistrationRepository {

	private final ExternalAccountJpaRepository accounts;

	private final PendingRegistrationJpaRepository pending;

	RegistrationRepositoryAdapter(ExternalAccountJpaRepository accounts, PendingRegistrationJpaRepository pending) {
		this.accounts = accounts;
		this.pending = pending;
	}

	@Override
	public Optional<UUID> findUserId(ExternalAccount account) {
		return accounts.findById(ExternalAccountId.of(account)).map(ExternalAccountJpaEntity::userId);
	}

	@Override
	public Optional<PendingRegistration> findPending(ExternalAccount account) {
		return pending.findByIssuerAndSubject(account.issuer(), account.subject())
			.map(PendingRegistrationJpaEntity::toPendingRegistration);
	}

	@Override
	public boolean insertPending(PendingRegistration registration) {
		// Insert first: the unique constraint, not a prior lookup, decides a race
		// (TECHNOLOGY-016 point 8). The domain types exclude every other violation.
		try {
			pending.saveAndFlush(new PendingRegistrationJpaEntity(registration));
			return true;
		}
		catch (DataIntegrityViolationException e) {
			return false;
		}
	}

	@Override
	@Transactional(transactionManager = "identityTransactionManager")
	public void complete(PendingRegistration registration, UUID userId, Instant now) {
		if (pending.remove(registration.id()) == 1) {
			accounts.save(new ExternalAccountJpaEntity(ExternalAccountId.of(registration.account()), userId, now));
		}
	}

	@Override
	public void discard(PendingRegistration registration) {
		pending.remove(registration.id());
	}

}
