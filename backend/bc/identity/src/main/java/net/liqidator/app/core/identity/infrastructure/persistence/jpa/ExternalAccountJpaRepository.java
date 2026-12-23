package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data access to {@link ExternalAccountJpaEntity}. */
interface ExternalAccountJpaRepository extends JpaRepository<ExternalAccountJpaEntity, ExternalAccountId> {

}
