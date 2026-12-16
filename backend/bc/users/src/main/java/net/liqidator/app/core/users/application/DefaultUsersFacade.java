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
import org.springframework.stereotype.Service;

@Service
class DefaultUsersFacade implements UsersFacade {

	private final UserRepository users;

	private final Clock clock;

	DefaultUsersFacade(UserRepository users, Clock clock) {
		this.users = users;
		this.clock = clock;
	}

	@Override
	public String name() {
		return "users";
	}

	@Override
	public UUID register(UUID registrationId, String email, String firstName, String lastName) {
		Objects.requireNonNull(registrationId, "registrationId");
		return users.insertOrFind(registrationId, User.register(email, firstName, lastName));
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
