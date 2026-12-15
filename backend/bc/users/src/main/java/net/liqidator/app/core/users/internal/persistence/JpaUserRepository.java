package net.liqidator.app.core.users.internal.persistence;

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
        // Insert first: the unique constraint, not a prior lookup, decides a race (TECHNOLOGY-016 point 8).
        try {
            return users.saveAndFlush(new UserEntity(registrationId, user)).getId();
        } catch (DataIntegrityViolationException e) {
            return users.findByRegistrationId(registrationId).map(UserEntity::getId).orElseThrow(() -> e);
        }
    }
}
