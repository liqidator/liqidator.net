package net.liqidator.app.core.users.application;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.liqidator.app.core.users.api.UserNotFoundException;
import net.liqidator.app.core.users.api.UserProfile;
import net.liqidator.app.core.users.api.UsersFacade;
import net.liqidator.app.core.users.domain.model.User;
import net.liqidator.app.core.users.domain.repository.UserRepository;
import net.liqidator.app.shared.idempotency.Fingerprint;
import net.liqidator.app.shared.idempotency.IdempotentOperations;
import net.liqidator.app.shared.idempotency.IdempotentRequest;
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
	public UUID register(String caller, UUID idempotencyKey, String email, String firstName, String lastName) {
		var user = User.register(email, firstName, lastName);
		// The normalized values, so that a repetition with extra spaces is the same
		// request.
		var fingerprint = Fingerprint.of(user.email(), user.firstName(), user.lastName());
		return UUID.fromString(
				idempotent.execute(new IdempotentRequest(caller, "users.register", idempotencyKey, fingerprint), () -> {
					users.insert(user);
					return user.id().toString();
				}));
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

	private static UserProfile profile(User u) {
		return new UserProfile(u.id(), u.email(), u.firstName(), u.lastName());
	}

}
