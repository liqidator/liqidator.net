package app.core.users.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import app.core.users.domain.model.User;
import org.springframework.data.domain.Persistable;

/** The JPA mapping of the {@code users.app_user} table; never leaves this package. */
@Entity
@Table(name = "app_user")
class UserJpaEntity implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(nullable = false, length = User.MAX_EMAIL_LENGTH)
	private String email;

	@Column(name = "first_name", length = User.MAX_NAME_LENGTH)
	private String firstName;

	@Column(name = "last_name", length = User.MAX_NAME_LENGTH)
	private String lastName;

	@Column(name = "date_of_birth")
	private LocalDate dateOfBirth;

	// Soft delete (BUSINESS/USERS-004): set only by UserJpaRepository.markDeleted.
	@Column(name = "deleted_at")
	private Instant deletedAt;

	// The id is assigned by the domain, so Spring Data cannot infer newness from it and
	// would merge.
	@Transient
	private boolean isNew = true;

	protected UserJpaEntity() {
	}

	UserJpaEntity(User user) {
		this.id = user.id();
		this.email = user.email();
		this.firstName = user.firstName();
		this.lastName = user.lastName();
		this.dateOfBirth = user.dateOfBirth();
	}

	User toUser() {
		return new User(id, email, firstName, lastName, dateOfBirth);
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
