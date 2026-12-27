package app.core.users.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import app.core.users.api.ProposedProfile;
import app.core.users.api.UserNotFoundException;
import app.core.users.api.UserProfile;
import app.core.users.api.UsersFacade;
import app.core.users.domain.model.User;
import app.core.users.domain.repository.UserRepository;
import app.shared.idempotency.Fingerprint;
import app.shared.idempotency.IdempotentOperations;
import app.shared.idempotency.IdempotentRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
class DefaultUsersFacade implements UsersFacade {

	private final UserRepository users;

	private final IdempotentOperations idempotent;

	private final Clock clock;

	DefaultUsersFacade(UserRepository users, @Qualifier("usersIdempotentOperations") IdempotentOperations idempotent,
			Clock clock) {
		this.users = users;
		this.idempotent = idempotent;
		this.clock = clock;
	}

	@Override
	public String name() {
		return "users";
	}

	@Override
	public UUID register(String caller, UUID idempotencyKey, String email, String firstName, String lastName,
			LocalDate dateOfBirth) {
		var user = User.register(email, firstName, lastName, dateOfBirth, LocalDate.now(clock));
		// The normalized values, so that a repetition with extra spaces is the same
		// request.
		var fingerprint = fingerprint(user);
		return UUID.fromString(
				idempotent.execute(new IdempotentRequest(caller, "users.register", idempotencyKey, fingerprint), () -> {
					users.insert(user);
					return user.id().toString();
				}));
	}

	@Override
	public ProposedProfile usable(ProposedProfile proposed) {
		return new ProposedProfile(User.usableEmail(proposed.email()), User.usableName(proposed.firstName()),
				User.usableName(proposed.lastName()),
				User.usableDateOfBirth(proposed.dateOfBirth(), LocalDate.now(clock)));
	}

	@Override
	public Optional<UserProfile> find(UUID userId) {
		Objects.requireNonNull(userId, "userId");
		return users.findActive(userId).map(DefaultUsersFacade::profile);
	}

	@Override
	public List<UserProfile> list() {
		return users.findAllActive().stream().map(DefaultUsersFacade::profile).toList();
	}

	@Override
	public void delete(UUID userId) {
		Objects.requireNonNull(userId, "userId");
		if (!users.markDeleted(userId, clock.instant())) {
			throw new UserNotFoundException(userId);
		}
	}

	/**
	 * The date is included only when there is one: keys stored before it existed must
	 * still match.
	 */
	private static String fingerprint(User user) {
		return (user.dateOfBirth() != null)
				? Fingerprint.of(user.email(), user.firstName(), user.lastName(), user.dateOfBirth().toString())
				: Fingerprint.of(user.email(), user.firstName(), user.lastName());
	}

	private static UserProfile profile(User u) {
		return new UserProfile(u.id(), u.email(), u.firstName(), u.lastName());
	}

}
