package net.liqidator.app.core;

import java.util.Collections;
import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.core.identity.api.RegistrationState;
import net.liqidator.app.core.identity.domain.exception.ConcurrentRegistrationException;
import net.liqidator.app.core.identity.domain.model.ExternalAccount;
import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.model.Profile;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;
import net.liqidator.app.core.users.api.UserProfile;
import net.liqidator.app.core.users.api.UsersFacade;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** BUSINESS/IDENTITY-005 with the real Users BC and PostgreSQL. */
@SpringBootTest
class FirstLoginTest extends UsersDatabaseTest {

	private static final String ISSUER = "https://issuer.test/realms/liqidator";

	@Autowired
	IdentityFacade identity;

	@Autowired
	RegistrationRepository registrations;

	@Autowired
	UsersFacade users;

	private final String subject = UUID.randomUUID().toString();

	private final String email = subject + "@example.com";

	@Test
	void aVerifiedEmailCreatesAndLinksTheUser() {
		assertThat(identity.registration(login("Ada")).state()).isEqualTo(RegistrationState.NOT_STARTED);

		assertThat(identity.completeLogin(login("Ada"))).isEqualTo(RegistrationState.REGISTERED);

		assertThat(identity.registration(login("Ada")).state()).isEqualTo(RegistrationState.REGISTERED);
		assertThat(users.find(linkedUser())).contains(new UserProfile(linkedUser(), email, "Ada", "Lovelace"));
		assertThat(pendingRows()).isZero();
	}

	@Test
	void laterLoginsChangeNothing() {
		identity.completeLogin(login("Ada"));
		var userId = linkedUser();

		assertThat(identity.completeLogin(login("Augusta"))).isEqualTo(RegistrationState.REGISTERED);

		assertThat(linkedUser()).isEqualTo(userId);
		assertThat(users.find(userId).orElseThrow().firstName()).isEqualTo("Ada");
		assertThat(usersWithEmail()).isOne();
		assertThat(pendingRows()).isZero();
	}

	@Test
	void withoutAVerifiedEmailNothingIsStored() {
		for (var login : new ExternalLogin[] { new ExternalLogin(ISSUER, subject, email, false, "Ada", null),
				new ExternalLogin(ISSUER, subject, null, true, "Ada", null),
				new ExternalLogin(ISSUER, subject, " ", true, "Ada", null),
				new ExternalLogin(ISSUER, subject, "not-an-address", true, "Ada", null) }) {
			assertThat(identity.registration(login).state()).isEqualTo(RegistrationState.EMAIL_REQUIRED);
			assertThat(identity.completeLogin(login)).isEqualTo(RegistrationState.EMAIL_REQUIRED);
		}
		assertThat(pendingRows()).isZero();
		assertThat(usersWithEmail()).isZero();
	}

	@Test
	void anUnusableNameDoesNotBlockTheRegistration() {
		var login = new ExternalLogin(ISSUER, subject, email, true, "x".repeat(101), "a\u0000b");

		assertThat(identity.completeLogin(login)).isEqualTo(RegistrationState.REGISTERED);
		assertThat(users.find(linkedUser())).contains(new UserProfile(linkedUser(), email, null, null));
	}

	@Test
	void parallelFirstLoginsGiveOneUser() throws Exception {
		Callable<RegistrationState> login = () -> identity.completeLogin(login("Ada"));
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (var result : executor.invokeAll(Collections.nCopies(20, login))) {
				assertThat(result.get()).isEqualTo(RegistrationState.REGISTERED);
			}
		}
		assertThat(usersWithEmail()).isOne();
		assertThat(linkedUser()).isNotNull();
		assertThat(pendingRows()).isZero();
	}

	@Test
	void aStopBeforeTheUserIsCreatedContinuesWithTheStoredData() {
		registrations.insertPending(pending());
		assertThat(identity.registration(login("Augusta")).state()).isEqualTo(RegistrationState.COMPLETING);

		assertThat(identity.completeLogin(login("Augusta"))).isEqualTo(RegistrationState.REGISTERED);

		assertThat(users.find(linkedUser()).orElseThrow().firstName()).isEqualTo("Ada");
		assertThat(usersWithEmail()).isOne();
	}

	@Test
	void aStopAfterTheUserIsCreatedLinksThatUser() {
		var pending = pending();
		registrations.insertPending(pending);
		var userId = users.register("identity", pending.idempotencyKey(), email, "Ada", "Lovelace");

		assertThat(identity.completeLogin(login("Augusta"))).isEqualTo(RegistrationState.REGISTERED);

		assertThat(linkedUser()).isEqualTo(userId);
		assertThat(usersWithEmail()).isOne();
	}

	@Test
	void linkingAndRemovingThePendingRegistrationAreOneTransaction() {
		var pending = pending();
		registrations.insertPending(pending);
		admin()
			.sql("INSERT INTO identity.external_account (issuer, subject, user_id, linked_at) VALUES (?, ?, ?, now())")
			.params(ISSUER, subject, UUID.randomUUID())
			.update();

		// The account is already linked, so the insert of the link fails.
		assertThatThrownBy(() -> registrations.complete(pending, UUID.randomUUID(), java.time.Instant.now()))
			.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(pendingRows()).isOne();
	}

	@Test
	void aLinkedAccountGetsNoSecondRegistration() {
		// What a parallel request saves when the first has just finished.
		identity.completeLogin(login("Ada"));

		assertThatThrownBy(() -> registrations.insertPending(pending()))
			.isInstanceOf(ConcurrentRegistrationException.class);

		assertThat(pendingRows()).isZero();
	}

	@Test
	void aPendingRegistrationContinuesEvenIfTheEmailIsNoLongerVerified() {
		registrations.insertPending(pending());

		assertThat(identity.completeLogin(new ExternalLogin(ISSUER, subject, null, false, null, null)))
			.isEqualTo(RegistrationState.REGISTERED);
	}

	@Test
	void twoAccountsWithOneEmailGetTwoUsers() {
		identity.completeLogin(login("Ada"));
		identity.completeLogin(new ExternalLogin(ISSUER, subject + "-2", email, true, "Ada", "Lovelace"));
		identity.completeLogin(new ExternalLogin("https://other.test", subject, email, true, "Ada", "Lovelace"));

		assertThat(usersWithEmail()).isEqualTo(3);
	}

	@Test
	void aDeletedUserIsNotCreatedAgain() {
		identity.completeLogin(login("Ada"));
		users.delete(linkedUser());

		assertThat(identity.registration(login("Ada")).state()).isEqualTo(RegistrationState.USER_DELETED);
		assertThat(identity.completeLogin(login("Ada"))).isEqualTo(RegistrationState.USER_DELETED);
		assertThat(usersWithEmail()).isOne(); // the deleted row
	}

	@Test
	void anAccountWithoutSubjectIsRejected() {
		for (var invalid : new String[] { null, " ", "x".repeat(256) }) {
			assertThatThrownBy(
					() -> identity.completeLogin(new ExternalLogin(ISSUER, invalid, email, true, null, null)))
				.isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Test
	void personalDataIsNotPrinted() {
		assertThat(login("Ada") + " " + pending()).doesNotContain(email, "Ada", "Lovelace");
	}

	@Test
	void everyStateIsKnownToTheContract() {
		assertThat(EnumSet.allOf(net.liqidator.app.contracts.identity.v1.RegistrationState.class))
			.filteredOn(state -> state.name().matches("REGISTRATION_STATE_(?!UNSPECIFIED).*"))
			.hasSameSizeAs(RegistrationState.values());
	}

	private ExternalLogin login(String firstName) {
		return new ExternalLogin(ISSUER, subject, email, true, firstName, "Lovelace");
	}

	private PendingRegistration pending() {
		return PendingRegistration.verified(new ExternalAccount(ISSUER, subject), new Profile(email, "Ada", "Lovelace"),
				java.time.Instant.now());
	}

	private UUID linkedUser() {
		return admin().sql("SELECT user_id FROM identity.external_account WHERE issuer = ? AND subject = ?")
			.params(ISSUER, subject)
			.query(UUID.class)
			.single();
	}

	private long pendingRows() {
		return admin().sql("SELECT count(*) FROM identity.pending_registration WHERE subject = ?")
			.param(subject)
			.query(Long.class)
			.single();
	}

	private long usersWithEmail() {
		return admin().sql("SELECT count(*) FROM users.app_user WHERE email = ?")
			.param(email)
			.query(Long.class)
			.single();
	}

}
