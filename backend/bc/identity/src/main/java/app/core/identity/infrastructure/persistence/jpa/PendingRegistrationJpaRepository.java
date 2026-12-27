package app.core.identity.infrastructure.persistence.jpa;

import java.util.Optional;
import java.util.UUID;

import app.core.identity.application.IdentityTransactions;
import app.core.identity.domain.model.Profile;
import app.core.identity.domain.model.SentCode;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Data access to {@link PendingRegistrationJpaEntity}. Every change is one atomic
 * statement with its condition: it returns 1, or 0 if another request was first. It
 * counts the version up, because it bypasses Hibernate's own check.
 */
interface PendingRegistrationJpaRepository extends JpaRepository<PendingRegistrationJpaEntity, UUID> {

	Optional<PendingRegistrationJpaEntity> findByIssuerAndSubject(String issuer, String subject);

	@Modifying
	@Transactional(transactionManager = IdentityTransactions.MANAGER)
	@Query("""
			update PendingRegistrationJpaEntity p set p.email = :#{#profile.email}, p.firstName = :#{#profile.firstName},
			p.lastName = :#{#profile.lastName}, p.dateOfBirth = :#{#profile.dateOfBirth},
			p.codeHash = :#{#code.hash}, p.codeValidUntil = :#{#code.validUntil},
			p.codeAttempts = 0, p.codesSent = :#{#code.codesSent}, p.codesCountedSince = :#{#code.countedSince},
			p.codeSentAt = :#{#code.sentAt}, p.version = p.version + 1
			where p.id = :id and p.version = :version""")
	int replaceCode(@Param("id") UUID id, @Param("version") long version, @Param("profile") Profile profile,
			@Param("code") SentCode code);

	@Modifying
	@Transactional(transactionManager = IdentityTransactions.MANAGER)
	@Query("""
			update PendingRegistrationJpaEntity p set p.codeAttempts = p.codeAttempts + 1, p.version = p.version + 1
			where p.id = :id and p.codeHash = :hash and p.codeAttempts < :max""")
	int countAttempt(@Param("id") UUID id, @Param("hash") String hash, @Param("max") int max);

	@Modifying
	@Transactional(transactionManager = IdentityTransactions.MANAGER)
	@Query("""
			update PendingRegistrationJpaEntity p set p.email = :#{#profile.email}, p.firstName = :#{#profile.firstName},
			p.lastName = :#{#profile.lastName}, p.dateOfBirth = :#{#profile.dateOfBirth},
			p.codeHash = null, p.codeValidUntil = null, p.codeAttempts = 0,
			p.codesSent = 0, p.codesCountedSince = null, p.codeSentAt = null, p.version = p.version + 1
			where p.id = :id and p.codeHash = :hash""")
	int markVerified(@Param("id") UUID id, @Param("hash") String hash, @Param("profile") Profile profile);

	@Modifying
	@Transactional(transactionManager = IdentityTransactions.MANAGER)
	@Query("delete from PendingRegistrationJpaEntity p where p.id = :id")
	int remove(@Param("id") UUID id);

}
