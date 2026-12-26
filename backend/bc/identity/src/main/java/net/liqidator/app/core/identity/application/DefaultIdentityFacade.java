package net.liqidator.app.core.identity.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.core.identity.api.Registration;
import net.liqidator.app.core.identity.api.RegistrationBusyException;
import net.liqidator.app.core.identity.api.RegistrationRefusedException;
import net.liqidator.app.core.identity.api.RegistrationRefusedException.Reason;
import net.liqidator.app.core.identity.api.RegistrationState;
import net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException;
import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.model.Profile;
import net.liqidator.app.core.identity.domain.model.VerificationCode;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;
import net.liqidator.app.core.users.api.UsersFacade;

import org.springframework.stereotype.Service;

/**
 * No method here is one transaction: Users commits on its own, and no transaction spans
 * two BCs. Each step is saved on its own, and a step that loses a race starts over with
 * what the winner saved.
 */
@Service
class DefaultIdentityFacade implements IdentityFacade {

	/** Each lost race means another request got ahead, so more are not expected. */
	private static final int MAX_TRIES = 10;

	private final RegistrationRepository registrations;

	private final VerificationCodes codes;

	private final UsersFacade users;

	private final Clock clock;

	DefaultIdentityFacade(RegistrationRepository registrations, VerificationCodes codes, UsersFacade users,
			Clock clock) {
		this.registrations = registrations;
		this.codes = codes;
		this.users = users;
		this.clock = clock;
	}

	@Override
	public String name() {
		return "identity";
	}

	@Override
	public Registration registration(ExternalLogin login) {
		var account = account(login);
		var linked = registrations.findUserId(account);
		if (linked.isPresent()) {
			return new Registration(stateOf(linked.get()), null);
		}
		var pending = registrations.findPending(account);
		var verifiedLogin = verifiedProfile(login).isPresent();
		if (pending.isPresent()) {
			return pending.get().isVerified() || verifiedLogin ? new Registration(RegistrationState.COMPLETING, null)
					: new Registration(RegistrationState.CODE_SENT, pending.get().profile().email());
		}
		return verifiedLogin ? new Registration(RegistrationState.NOT_STARTED, null)
				: new Registration(RegistrationState.EMAIL_REQUIRED, login.email());
	}

	@Override
	public RegistrationState completeLogin(ExternalLogin login) {
		var account = account(login);
		return repeatedly(() -> unlessLinked(account, () -> {
			var profile = verifiedProfile(login);
			var pending = registrations.findPending(account);
			if (pending.isPresent() && pending.get().isVerified()) {
				return finish(pending.get());
			}
			if (profile.isEmpty()) {
				return pending.isPresent() ? RegistrationState.CODE_SENT : RegistrationState.EMAIL_REQUIRED;
			}
			if (pending.isPresent()) {
				return verified(pending.get(), profile.get());
			}
			var started = PendingRegistration.verified(account, profile.get(), clock.instant());
			registrations.insertPending(started);
			return finish(started);
		}));
	}

	@Override
	public RegistrationState submitEmail(ExternalLogin login, String email) {
		var account = account(login);
		var entered = Profile.entered(email, login.firstName(), login.lastName(), login.dateOfBirth(),
				LocalDate.now(clock));
		if (verifiedProfile(login).isPresent()) {
			return completeLogin(login);
		}
		return repeatedly(() -> unlessLinked(account, () -> {
			var pending = registrations.findPending(account);
			var code = VerificationCode.random();
			var now = clock.instant();
			if (pending.isEmpty()) {
				codes.sendFirst(PendingRegistration.awaiting(code, account, entered, now), code);
				return RegistrationState.CODE_SENT;
			}
			if (pending.get().isVerified()) {
				return RegistrationState.COMPLETING;
			}
			var sent = pending.get().sentCode();
			if (sent.tooSoonForNext(now)) {
				if (sent.usedUp() || !pending.get().profile().email().equals(entered.email())) {
					throw new RegistrationRefusedException(Reason.RESEND_TOO_SOON);
				}
				return RegistrationState.CODE_SENT; // a repeated request
			}
			if (sent.limitReached(now)) {
				throw new RegistrationRefusedException(Reason.TOO_MANY_CODES);
			}
			codes.sendNext(pending.get().awaitingNext(code, entered, now), code);
			return RegistrationState.CODE_SENT;
		}));
	}

	@Override
	public RegistrationState submitCode(ExternalLogin login, String code) {
		var account = account(login);
		var entered = new VerificationCode(code);
		return repeatedly(() -> unlessLinked(account, () -> {
			var found = registrations.findPending(account);
			if (found.isEmpty()) {
				return registration(login).state();
			}
			var pending = found.get();
			if (pending.isVerified()) {
				return finish(pending);
			}
			if (pending.sentCode().expired(clock.instant())) {
				throw new RegistrationRefusedException(Reason.CODE_EXPIRED);
			}
			if (pending.sentCode().usedUp()) {
				throw new RegistrationRefusedException(Reason.TOO_MANY_ATTEMPTS);
			}
			registrations.countAttempt(pending);
			if (!entered.hashFor(pending.id()).equals(pending.sentCode().hash())) {
				throw new RegistrationRefusedException(Reason.CODE_WRONG);
			}
			return verified(pending, pending.profile());
		}));
	}

	private RegistrationState verified(PendingRegistration pending, Profile profile) {
		var verified = pending.verifiedAs(profile);
		registrations.markVerified(pending, verified);
		return finish(verified);
	}

	private RegistrationState finish(PendingRegistration pending) {
		var profile = pending.profile();
		var userId = users.register(name(), pending.idempotencyKey(), profile.email(), profile.firstName(),
				profile.lastName(), profile.dateOfBirth());
		registrations.complete(pending, userId, clock.instant());
		return stateOf(userId);
	}

	private RegistrationState unlessLinked(ExternalAccount account, Supplier<RegistrationState> step) {
		return registrations.findUserId(account).map(this::stateOf).orElseGet(step);
	}

	private static RegistrationState repeatedly(Supplier<RegistrationState> step) {
		ConcurrentRegistrationException lost = null;
		for (var i = 0; i < MAX_TRIES; i++) {
			try {
				return step.get();
			}
			catch (ConcurrentRegistrationException e) {
				lost = e;
			}
		}
		throw new RegistrationBusyException(lost);
	}

	private RegistrationState stateOf(UUID userId) {
		return users.find(userId).isPresent() ? RegistrationState.REGISTERED : RegistrationState.USER_DELETED;
	}

	private static ExternalAccount account(ExternalLogin login) {
		return new ExternalAccount(login.issuer(), login.subject());
	}

	private Optional<Profile> verifiedProfile(ExternalLogin login) {
		return Profile.verified(login.email(), login.emailVerified(), login.firstName(), login.lastName(),
				login.dateOfBirth(), LocalDate.now(clock));
	}

}
