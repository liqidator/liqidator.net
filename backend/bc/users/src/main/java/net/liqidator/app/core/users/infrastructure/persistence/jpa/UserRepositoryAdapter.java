package net.liqidator.app.core.users.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.domain.repository.UserRepository;
import net.liqidator.app.core.users.domain.model.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

/**
 * The persistence adapter of the Users BC: implements the application port
 * {@link UserRepository} with JPA and maps between {@link User} and
 * {@link UserJpaEntity}.
 */
@Repository
class UserRepositoryAdapter implements UserRepository {

	private final UserJpaRepository users;

	UserRepositoryAdapter(UserJpaRepository users) {
		this.users = users;
	}

	@Override
	public UUID insertOrFind(UUID registrationId, User user) {
		// Insert first: the unique constraint, not a prior lookup, decides a race
		// (TECHNOLOGY-016 point 8).
		try {
			return users.saveAndFlush(new UserJpaEntity(registrationId, user)).getId();
		}
		catch (DataIntegrityViolationException e) {
			return users.findByRegistrationId(registrationId).map(UserJpaEntity::getId).orElseThrow(() -> e);
		}
	}

	@Override
	public Optional<User> findActive(UUID id) {
		return users.findByIdAndDeletedAtIsNull(id).map(UserJpaEntity::toUser);
	}

	@Override
	public List<User> findAllActive() {
		return users.findByDeletedAtIsNullOrderByEmailAscIdAsc().stream().map(UserJpaEntity::toUser).toList();
	}

	@Override
	public boolean markDeleted(UUID id, Instant at) {
		return users.markDeleted(id, at) > 0;
	}

}
