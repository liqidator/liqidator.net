package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import net.liqidator.app.core.users.api.UsersFacade;
import net.liqidator.app.core.users.domain.repository.UserRepository;
import net.liqidator.app.shared.idempotency.Fingerprint;
import net.liqidator.app.shared.idempotency.IdempotencyKeyReusedException;
import net.liqidator.app.core.users.domain.model.User;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.util.ExceptionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@SpringBootTest
class UserRegistrationTest extends UsersDatabaseTest {

	private static final String CALLER = "test";

	private static final LocalDate BORN = LocalDate.of(1990, 2, 28);

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

	@Autowired
	UsersFacade users;

	@Autowired
	UserRepository repository;

	@Test
	void theAdapterMapsEveryField() {
		var user = User.register("map@example.com", null, "Lovelace", BORN, TODAY);

		repository.insert(user);

		var row = admin().sql("SELECT * FROM users.app_user WHERE id = ?").param(user.id()).query().singleRow();
		assertThat(row).containsEntry("email", "map@example.com")
			.containsEntry("first_name", null)
			.containsEntry("last_name", "Lovelace")
			.containsEntry("date_of_birth", java.sql.Date.valueOf(BORN))
			.containsEntry("deleted_at", null);
		assertThat(repository.findActive(user.id())).contains(user);
	}

	@Test
	void insertingTheSameIdTwiceFails() {
		var user = User.register("same-id@example.com", null, null, null, TODAY);
		repository.insert(user);

		assertThatThrownBy(() -> repository.insert(user)).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(countByEmail("same-id@example.com")).isOne();
	}

	@Test
	void startupFailsWhenTheSchemaDoesNotMatchTheEntity() {
		admin().sql("ALTER TABLE users.app_user RENAME COLUMN last_name TO surname").update();
		try {
			assertThatThrownBy(() -> new SpringApplicationBuilder(CoreApplication.class).run(settings().entrySet()
				.stream()
				.map(setting -> "--" + setting.getKey() + "=" + setting.getValue())
				.toArray(String[]::new))).rootCause().hasMessageContaining("missing column [last_name]");
		}
		finally {
			admin().sql("ALTER TABLE users.app_user RENAME COLUMN surname TO last_name").update();
		}
	}

	@Test
	void storesTheProfileUnderAGeneratedUserId() {
		var userId = users.register(CALLER, UUID.randomUUID(), " ada@example.com ", "Ada", null, null);

		var row = admin().sql("SELECT email, first_name, last_name FROM users.app_user WHERE id = ?")
			.param(userId)
			.query()
			.singleRow();
		assertThat(row).containsEntry("email", "ada@example.com")
			.containsEntry("first_name", "Ada")
			.containsEntry("last_name", null);
	}

	@Test
	void usersMayShareAnEmail() {
		var first = users.register(CALLER, UUID.randomUUID(), "shared@example.com", null, null, null);
		var second = users.register(CALLER, UUID.randomUUID(), "shared@example.com", null, null, null);

		assertThat(second).isNotEqualTo(first);
		assertThat(countByEmail("shared@example.com")).isEqualTo(2);
	}

	@Test
	void aRepeatedRegistrationReturnsTheFirstUser() {
		var key = UUID.randomUUID();
		var first = users.register(CALLER, key, "retry@example.com", "First", null, null);

		assertThat(users.register(CALLER, key, " retry@example.com ", "First ", "", null)).isEqualTo(first);
		assertThat(countByEmail("retry@example.com")).isOne();
	}

	@Test
	void theSameKeyWithOtherDataIsRejected() {
		var key = UUID.randomUUID();
		users.register(CALLER, key, "one@example.com", null, null, null);

		assertThatThrownBy(() -> users.register(CALLER, key, "two@example.com", null, null, null))
			.isInstanceOf(IdempotencyKeyReusedException.class);
		assertThat(countByEmail("two@example.com")).isZero();
	}

	@Test
	void anotherDateOfBirthIsOtherData() {
		var key = UUID.randomUUID();
		var first = users.register(CALLER, key, "born@example.com", null, null, BORN);

		assertThat(users.register(CALLER, key, "born@example.com", null, null, BORN)).isEqualTo(first);
		for (var other : new LocalDate[] { null, BORN.plusDays(1) }) {
			assertThatThrownBy(() -> users.register(CALLER, key, "born@example.com", null, null, other))
				.isInstanceOf(IdempotencyKeyReusedException.class);
		}
		assertThat(countByEmail("born@example.com")).isOne();
	}

	@Test
	void aKeyUsedBeforeTheDateOfBirthExistedReturnsItsUser() {
		var key = UUID.randomUUID();
		var userId = UUID.randomUUID();
		admin().sql("INSERT INTO users.app_user (id, email) VALUES (?, 'before@example.com')").param(userId).update();
		admin().sql("""
				INSERT INTO users.idempotency_key (caller, operation, key, fingerprint, result, created_at)
				VALUES (?, 'users.register', ?, ?, ?, now())""")
			.params(CALLER, key, Fingerprint.of("before@example.com", "Ada", null), userId.toString())
			.update();

		assertThat(users.register(CALLER, key, "before@example.com", "Ada", null, null)).isEqualTo(userId);
		assertThat(countByEmail("before@example.com")).isOne();
	}

	@Test
	void anotherCallerWithTheSameKeyCreatesAnotherUser() {
		var key = UUID.randomUUID();

		assertThat(users.register("a", key, "caller@example.com", null, null, null))
			.isNotEqualTo(users.register("b", key, "caller@example.com", null, null, null));
	}

	@Test
	void aLateRepetitionStillReturnsTheFirstUser() {
		var key = UUID.randomUUID();
		var first = users.register(CALLER, key, "late@example.com", null, null, null);
		admin().sql("UPDATE users.idempotency_key SET created_at = now() - interval '5 years' WHERE key = ?")
			.param(key)
			.update();

		assertThat(users.register(CALLER, key, "late@example.com", null, null, null)).isEqualTo(first);
	}

	@Test
	void theUserIsNotStoredWithoutItsKey() {
		admin().sql("ALTER TABLE users.idempotency_key ADD CONSTRAINT no_result CHECK (result IS NULL) NOT VALID")
			.update();
		try {
			assertThatThrownBy(() -> users.register(CALLER, UUID.randomUUID(), "atomic@example.com", null, null, null))
				.isInstanceOf(DataIntegrityViolationException.class);
		}
		finally {
			admin().sql("ALTER TABLE users.idempotency_key DROP CONSTRAINT no_result").update();
		}
		assertThat(countByEmail("atomic@example.com")).isZero();
	}

	@Test
	void concurrentRegistrationsCreateOneUser() throws Exception {
		var key = UUID.randomUUID();
		Callable<UUID> register = () -> users.register(CALLER, key, "race@example.com", null, null, null);
		var ids = new ArrayList<UUID>();
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (var result : executor.invokeAll(java.util.Collections.nCopies(20, register))) {
				ids.add(result.get());
			}
		}

		assertThat(ids).hasSize(20).containsOnly(ids.getFirst());
		assertThat(countByEmail("race@example.com")).isOne();
	}

	@Test
	void invalidInputStoresNothing() {
		var before = count();

		assertThatThrownBy(() -> users.register(CALLER, UUID.randomUUID(), "not-an-address", null, null, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> users.register(CALLER, null, "a@example.com", null, null, null))
			.isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> users.register(CALLER, UUID.randomUUID(), "a@example.com", null, null,
				LocalDate.now().plusDays(2)))
			.isInstanceOf(IllegalArgumentException.class);
		assertThat(count()).isEqualTo(before);
	}

	@Test
	void aDatabaseErrorDoesNotRevealTheRow() {
		admin().sql("ALTER TABLE users.app_user ADD CONSTRAINT no_ada CHECK (first_name <> 'Ada') NOT VALID").update();
		try {
			assertThatThrownBy(
					() -> users.register("secret-caller", UUID.randomUUID(), "private@example.com", "Ada", null, null))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(e -> assertThat(ExceptionUtils.readStackTrace(e)).contains("no_ada")
					.doesNotContain("private@example.com", "secret-caller"));
		}
		finally {
			admin().sql("ALTER TABLE users.app_user DROP CONSTRAINT no_ada").update();
		}
	}

	@Test
	void noRoleCanReadTheSchemaOfAnotherBc() {
		assertNoAccess("users", "identity.external_account");
		assertNoAccess("identity", "users.app_user");
		assertNoAccess("identity", "outbox.outbox_record");
		assertNoAccess("users", "outbox.outbox_record");
		assertNoAccess("outbox", "identity.external_account");
		assertNoAccess("outbox", "users.app_user");
	}

	private static void assertNoAccess(String role, String table) {
		var jdbc = JdbcClient.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), role, role + "-test"));

		assertThatThrownBy(() -> jdbc.sql("SELECT * FROM " + table).query().listOfRows()).rootCause()
			.isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501")); // insufficient_privilege
	}

	private static long count() {
		return admin().sql("SELECT count(*) FROM users.app_user").query(Long.class).single();
	}

	private static long countByEmail(String email) {
		return admin().sql("SELECT count(*) FROM users.app_user WHERE email = ?")
			.param(email)
			.query(Long.class)
			.single();
	}

}
