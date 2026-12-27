package app.core.identity.infrastructure.persistence.jpa;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import app.core.identity.domain.model.ExternalAccount;
import app.core.identity.domain.model.PendingRegistration;
import app.core.identity.domain.model.Profile;
import app.core.identity.domain.model.SentCode;

import org.springframework.data.domain.Persistable;

/**
 * The JPA mapping of {@code identity.pending_registration}; never leaves this package.
 */
@Entity
@Table(name = "pending_registration")
class PendingRegistrationJpaEntity implements Persistable<UUID> {

	// Column sizes of V1__create_registration.sql and V2__add_verification_code.sql.
	private static final int EMAIL_LENGTH = 254;

	private static final int NAME_LENGTH = 100;

	private static final int CODE_HASH_LENGTH = 64;

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private String issuer;

	@Column(nullable = false, updatable = false)
	private String subject;

	@Column(name = "idempotency_key", nullable = false, updatable = false)
	private UUID idempotencyKey;

	@Column(nullable = false, length = EMAIL_LENGTH)
	private String email;

	@Column(name = "first_name", length = NAME_LENGTH)
	private String firstName;

	@Column(name = "last_name", length = NAME_LENGTH)
	private String lastName;

	@Column(name = "date_of_birth")
	private LocalDate dateOfBirth;

	/** Null, like the other columns of the code, once the email is verified. */
	@Column(name = "code_hash", length = CODE_HASH_LENGTH)
	private String codeHash;

	@Column(name = "code_valid_until")
	private Instant codeValidUntil;

	@Column(name = "code_attempts", nullable = false)
	private int codeAttempts;

	@Column(name = "codes_sent", nullable = false)
	private int codesSent;

	@Column(name = "codes_counted_since")
	private Instant codesCountedSince;

	@Column(name = "code_sent_at")
	private Instant codeSentAt;

	@Version
	@Column(nullable = false)
	private long version;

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
		this.dateOfBirth = registration.profile().dateOfBirth();
		var code = registration.sentCode();
		if (code != null) {
			this.codeHash = code.hash();
			this.codeValidUntil = code.validUntil();
			this.codeAttempts = code.attempts();
			this.codesSent = code.codesSent();
			this.codesCountedSince = code.countedSince();
			this.codeSentAt = code.sentAt();
		}
		this.createdAt = registration.createdAt();
	}

	PendingRegistration toPendingRegistration() {
		return new PendingRegistration(id, new ExternalAccount(issuer, subject), idempotencyKey,
				new Profile(email, firstName, lastName, dateOfBirth), sentCode(), createdAt, version);
	}

	private SentCode sentCode() {
		return codeHash == null ? null
				: new SentCode(codeHash, codeValidUntil, codeAttempts, codesSent, codesCountedSince, codeSentAt);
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
