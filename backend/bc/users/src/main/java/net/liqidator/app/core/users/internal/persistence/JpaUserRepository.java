package net.liqidator.app.core.users.internal.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.internal.application.UserRepository;
import net.liqidator.app.core.users.internal.domain.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
class JpaUserRepository implements UserRepository {

	private final UserJpaRepository users;

	JpaUserRepository(UserJpaRepository users) {
		this.users = users;
	}

	@Override
	public UUID insertOrFind(UUID registrationId, User user) {
		// Insert first: the unique constraint, not a prior lookup, decides a race
		// (TECHNOLOGY-016 point 8).
		try {
			return users.saveAndFlush(new UserEntity(registrationId, user)).getId();
		}
		catch (DataIntegrityViolationException e) {
			return users.findByRegistrationId(registrationId).map(UserEntity::getId).orElseThrow(() -> e);
		}
	}

	@Override
	public Optional<User> findActive(UUID id) {
		return users.findByIdAndDeletedAtIsNull(id).map(UserEntity::toUser);
	}

	@Override
	public List<User> findAllActive() {
		return users.findByDeletedAtIsNullOrderByEmailAscIdAsc().stream().map(UserEntity::toUser).toList();
	}

	@Override
	public boolean markDeleted(UUID id, Instant at) {
		return users.markDeleted(id, at) > 0;
	}

}
