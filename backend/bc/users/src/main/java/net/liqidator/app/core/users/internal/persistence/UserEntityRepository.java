package net.liqidator.app.core.users.internal.persistence;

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
 * Spring Data access to {@link UserEntity}. Used only by {@link UserPersistenceAdapter};
 * nothing outside this package sees entities.
 */
interface UserEntityRepository extends JpaRepository<UserEntity, UUID> {

	// Own transaction: a unique violation must not poison a caller's transaction.
	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	<S extends UserEntity> S saveAndFlush(S entity);

	Optional<UserEntity> findByRegistrationId(UUID registrationId);

	Optional<UserEntity> findByIdAndDeletedAtIsNull(UUID id);

	List<UserEntity> findByDeletedAtIsNullOrderByEmailAscIdAsc();

	/**
	 * One atomic statement: keeps the first deletion time. Returns 1 when the user
	 * exists, else 0.
	 */
	@Modifying(clearAutomatically = true)
	@Transactional(transactionManager = "usersTransactionManager")
	@Query("update UserEntity u set u.deletedAt = coalesce(u.deletedAt, :at) where u.id = :id")
	int markDeleted(@Param("id") UUID id, @Param("at") Instant at);

}
