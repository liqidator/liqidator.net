package net.liqidator.app.core.identity.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.core.identity.api.RegistrationState;
import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.model.VerifiedProfile;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;
import net.liqidator.app.core.users.api.UsersFacade;

import org.springframework.stereotype.Service;

@Service
class DefaultIdentityFacade implements IdentityFacade {

	private final RegistrationRepository registrations;

	private final UsersFacade users;

	private final Clock clock;

	DefaultIdentityFacade(RegistrationRepository registrations, UsersFacade users, Clock clock) {
		this.registrations = registrations;
		this.users = users;
		this.clock = clock;
	}

	@Override
	public String name() {
		return "identity";
	}

	@Override
	public RegistrationState registration(ExternalLogin login) {
		var account = account(login);
		var linked = registrations.findUserId(account);
		if (linked.isPresent()) {
			return stateOf(linked.get());
		}
		if (registrations.findPending(account).isPresent()) {
			return RegistrationState.COMPLETING;
		}
		return profile(login).isPresent() ? RegistrationState.NOT_STARTED : RegistrationState.EMAIL_REQUIRED;
	}

	// No @Transactional: Users commits on its own, and no transaction spans two BCs.
	@Override
	public RegistrationState completeLogin(ExternalLogin login) {
		var account = account(login);
		var linked = registrations.findUserId(account);
		if (linked.isPresent()) {
			return stateOf(linked.get());
		}
		var pending = registrations.findPending(account).or(() -> start(account, login));
		// Again, because a parallel call may have finished since the first look. Its
		// pending registration is then gone, and ours has a new key: using it would
		// create a second user.
		linked = registrations.findUserId(account);
		if (linked.isPresent()) {
			pending.ifPresent(registrations::discard);
			return stateOf(linked.get());
		}
		if (pending.isEmpty()) {
			return RegistrationState.EMAIL_REQUIRED;
		}
		return stateOf(finish(pending.get()));
	}

	private Optional<PendingRegistration> start(ExternalAccount account, ExternalLogin login) {
		return profile(login).flatMap(profile -> {
			var registration = PendingRegistration.start(account, profile, clock.instant());
			return registrations.insertPending(registration) ? Optional.of(registration)
					: registrations.findPending(account);
		});
	}

	private UUID finish(PendingRegistration pending) {
		var profile = pending.profile();
		var userId = users.register(name(), pending.idempotencyKey(), profile.email(), profile.firstName(),
				profile.lastName());
		registrations.complete(pending, userId, clock.instant());
		return userId;
	}

	private RegistrationState stateOf(UUID userId) {
		return users.find(userId).isPresent() ? RegistrationState.REGISTERED : RegistrationState.USER_DELETED;
	}

	private static ExternalAccount account(ExternalLogin login) {
		return new ExternalAccount(login.issuer(), login.subject());
	}

	private static Optional<VerifiedProfile> profile(ExternalLogin login) {
		return VerifiedProfile.of(login.email(), login.emailVerified(), login.firstName(), login.lastName());
	}

}
