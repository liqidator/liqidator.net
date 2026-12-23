package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/** The JPA mapping of {@code identity.external_account}; never leaves this package. */
@Entity
@Table(name = "external_account")
class ExternalAccountJpaEntity implements Persistable<ExternalAccountId> {

	@EmbeddedId
	private ExternalAccountId id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "linked_at", nullable = false, updatable = false)
	private Instant linkedAt;

	// The id is assigned, so Spring Data cannot infer newness from it and would merge.
	@Transient
	private boolean isNew = true;

	protected ExternalAccountJpaEntity() {
	}

	ExternalAccountJpaEntity(ExternalAccountId id, UUID userId, Instant linkedAt) {
		this.id = id;
		this.userId = userId;
		this.linkedAt = linkedAt;
	}

	UUID userId() {
		return userId;
	}

	@Override
	public ExternalAccountId getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return isNew;
	}

	@PostLoad
	@PostPersist
	void markStored() {
		isNew = false;
	}

}
