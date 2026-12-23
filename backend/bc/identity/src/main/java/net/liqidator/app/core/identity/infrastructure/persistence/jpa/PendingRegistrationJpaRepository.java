package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Spring Data access to {@link PendingRegistrationJpaEntity}. */
interface PendingRegistrationJpaRepository extends JpaRepository<PendingRegistrationJpaEntity, UUID> {

	Optional<PendingRegistrationJpaEntity> findByIssuerAndSubject(String issuer, String subject);

	/**
	 * One atomic statement. Returns 1 for the call that removed the row; a parallel call
	 * waits for its transaction and gets 0.
	 */
	@Modifying
	@Transactional(transactionManager = "identityTransactionManager")
	@Query("delete from PendingRegistrationJpaEntity p where p.id = :id")
	int remove(@Param("id") UUID id);

}
