package net.liqidator.app.core.users.internal.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {
    // Own transaction: a unique violation must not poison a caller's transaction.
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    <S extends UserEntity> S saveAndFlush(S entity);

    Optional<UserEntity> findByRegistrationId(UUID registrationId);
}
