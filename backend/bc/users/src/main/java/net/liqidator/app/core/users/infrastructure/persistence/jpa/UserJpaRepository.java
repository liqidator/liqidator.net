package net.liqidator.app.core.users.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Data access to {@link UserJpaEntity}. Used only by
 * {@link UserRepositoryAdapter}; nothing outside this package sees entities.
 */
interface UserJpaRepository extends JpaRepository<UserJpaEntity, UUID> {

	// Own transaction: a unique violation must not poison a caller's transaction.
	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	<S extends UserJpaEntity> S saveAndFlush(S entity);

	Optional<UserJpaEntity> findByRegistrationId(UUID registrationId);

	Optional<UserJpaEntity> findByIdAndDeletedAtIsNull(UUID id);

	List<UserJpaEntity> findByDeletedAtIsNullOrderByEmailAscIdAsc();

	/**
	 * One atomic statement: keeps the first deletion time. Returns 1 when the user
	 * exists, else 0.
	 */
	@Modifying(clearAutomatically = true)
	@Transactional(transactionManager = "usersTransactionManager")
	@Query("update UserJpaEntity u set u.deletedAt = coalesce(u.deletedAt, :at) where u.id = :id")
	int markDeleted(@Param("id") UUID id, @Param("at") Instant at);

}
