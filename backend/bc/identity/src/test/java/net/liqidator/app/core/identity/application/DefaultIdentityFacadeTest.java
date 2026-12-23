package net.liqidator.app.core.identity.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.RegistrationState;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;
import net.liqidator.app.core.users.api.UserProfile;
import net.liqidator.app.core.users.api.UsersFacade;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DefaultIdentityFacadeTest {

	private final RegistrationRepository registrations = mock();

	private final UsersFacade users = mock();

	/** Too narrow a moment to hit reliably with threads and a database. */
	@Test
	void aParallelLoginThatFinishedAfterTheFirstLookCreatesNoSecondUser() {
		var userId = UUID.randomUUID();
		given(registrations.findUserId(any())).willReturn(Optional.empty(), Optional.of(userId));
		given(registrations.findPending(any())).willReturn(Optional.empty());
		given(registrations.insertPending(any())).willReturn(true);
		given(users.find(userId)).willReturn(Optional.of(new UserProfile(userId, "a@b", null, null)));

		var state = new DefaultIdentityFacade(registrations, users, Clock.systemUTC())
			.completeLogin(new ExternalLogin("issuer", "subject", "a@b", true, null, null));

		assertThat(state).isEqualTo(RegistrationState.REGISTERED);
		verify(users, never()).register(any(), any(), any(), any(), any());
		verify(registrations).discard(any());
	}

}
