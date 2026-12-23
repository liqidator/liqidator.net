package net.liqidator.app.core.identity.infrastructure.persistence.jpa;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.model.VerifiedProfile;

import org.springframework.data.domain.Persistable;

/**
 * The JPA mapping of {@code identity.pending_registration}; never leaves this package.
 */
@Entity
@Table(name = "pending_registration")
class PendingRegistrationJpaEntity implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private String issuer;

	@Column(nullable = false, updatable = false)
	private String subject;

	@Column(name = "idempotency_key", nullable = false, updatable = false)
	private UUID idempotencyKey;

	@Column(nullable = false, length = 254)
	private String email;

	@Column(name = "first_name", length = 100)
	private String firstName;

	@Column(name = "last_name", length = 100)
	private String lastName;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	// The id is assigned, so Spring Data cannot infer newness from it and would merge.
	@Transient
	private boolean isNew = true;

	protected PendingRegistrationJpaEntity() {
	}

	PendingRegistrationJpaEntity(PendingRegistration registration) {
		this.id = registration.id();
		this.issuer = registration.account().issuer();
		this.subject = registration.account().subject();
		this.idempotencyKey = registration.idempotencyKey();
		this.email = registration.profile().email();
		this.firstName = registration.profile().firstName();
		this.lastName = registration.profile().lastName();
		this.createdAt = registration.createdAt();
	}

	PendingRegistration toPendingRegistration() {
		return new PendingRegistration(id, new ExternalAccount(issuer, subject), idempotencyKey,
				new VerifiedProfile(email, firstName, lastName), createdAt);
	}

	@Override
	public UUID getId() {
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
