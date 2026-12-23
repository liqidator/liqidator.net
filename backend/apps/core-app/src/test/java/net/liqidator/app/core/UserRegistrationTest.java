package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import net.liqidator.app.core.users.api.UsersFacade;
import net.liqidator.app.core.users.domain.repository.UserRepository;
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

	@Autowired
	UsersFacade users;

	@Autowired
	UserRepository repository;

	@Test
	void theAdapterMapsEveryField() {
		var user = User.register("map@example.com", null, "Lovelace");

		repository.insert(user);

		var row = admin().sql("SELECT * FROM users.app_user WHERE id = ?").param(user.id()).query().singleRow();
		assertThat(row).containsEntry("email", "map@example.com")
			.containsEntry("first_name", null)
			.containsEntry("last_name", "Lovelace")
			.containsEntry("deleted_at", null);
	}

	@Test
	void insertingTheSameIdTwiceFails() {
		var user = User.register("same-id@example.com", null, null);
		repository.insert(user);

		assertThatThrownBy(() -> repository.insert(user)).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(countByEmail("same-id@example.com")).isOne();
	}

	@Test
	void startupFailsWhenTheSchemaDoesNotMatchTheEntity() {
		admin().sql("ALTER TABLE users.app_user RENAME COLUMN last_name TO surname").update();
		try {
			assertThatThrownBy(() -> new SpringApplicationBuilder(CoreApplication.class).run(
					"--liqidator.users.datasource.jdbc-url=" + POSTGRES.getJdbcUrl(),
					"--liqidator.users.datasource.username=users", "--liqidator.users.datasource.password=users-test",
					"--liqidator.identity.datasource.jdbc-url=" + POSTGRES.getJdbcUrl(),
					"--liqidator.identity.datasource.username=identity",
					"--liqidator.identity.datasource.password=identity-test"))
				.rootCause()
				.hasMessageContaining("missing column [last_name]");
		}
		finally {
			admin().sql("ALTER TABLE users.app_user RENAME COLUMN surname TO last_name").update();
		}
	}

	@Test
	void storesTheProfileUnderAGeneratedUserId() {
		var userId = users.register(CALLER, UUID.randomUUID(), " ada@example.com ", "Ada", null);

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
		var first = users.register(CALLER, UUID.randomUUID(), "shared@example.com", null, null);
		var second = users.register(CALLER, UUID.randomUUID(), "shared@example.com", null, null);

		assertThat(second).isNotEqualTo(first);
		assertThat(countByEmail("shared@example.com")).isEqualTo(2);
	}

	@Test
	void aRepeatedRegistrationReturnsTheFirstUser() {
		var key = UUID.randomUUID();
		var first = users.register(CALLER, key, "retry@example.com", "First", null);

		assertThat(users.register(CALLER, key, " retry@example.com ", "First ", "")).isEqualTo(first);
		assertThat(countByEmail("retry@example.com")).isOne();
	}

	@Test
	void theSameKeyWithOtherDataIsRejected() {
		var key = UUID.randomUUID();
		users.register(CALLER, key, "one@example.com", null, null);

		assertThatThrownBy(() -> users.register(CALLER, key, "two@example.com", null, null))
			.isInstanceOf(IdempotencyKeyReusedException.class);
		assertThat(countByEmail("two@example.com")).isZero();
	}

	@Test
	void anotherCallerWithTheSameKeyCreatesAnotherUser() {
		var key = UUID.randomUUID();

		assertThat(users.register("a", key, "caller@example.com", null, null))
			.isNotEqualTo(users.register("b", key, "caller@example.com", null, null));
	}

	@Test
	void aLateRepetitionStillReturnsTheFirstUser() {
		var key = UUID.randomUUID();
		var first = users.register(CALLER, key, "late@example.com", null, null);
		admin().sql("UPDATE users.idempotency_key SET created_at = now() - interval '5 years' WHERE key = ?")
			.param(key)
			.update();

		assertThat(users.register(CALLER, key, "late@example.com", null, null)).isEqualTo(first);
	}

	@Test
	void theUserIsNotStoredWithoutItsKey() {
		admin().sql("ALTER TABLE users.idempotency_key ADD CONSTRAINT no_result CHECK (result IS NULL) NOT VALID")
			.update();
		try {
			assertThatThrownBy(() -> users.register(CALLER, UUID.randomUUID(), "atomic@example.com", null, null))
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
		Callable<UUID> register = () -> users.register(CALLER, key, "race@example.com", null, null);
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

		assertThatThrownBy(() -> users.register(CALLER, UUID.randomUUID(), "not-an-address", null, null))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> users.register(CALLER, null, "a@example.com", null, null))
			.isInstanceOf(NullPointerException.class);
		assertThat(count()).isEqualTo(before);
	}

	@Test
	void aDatabaseErrorDoesNotRevealTheRow() {
		admin().sql("ALTER TABLE users.app_user ADD CONSTRAINT no_ada CHECK (first_name <> 'Ada') NOT VALID").update();
		try {
			assertThatThrownBy(
					() -> users.register("secret-caller", UUID.randomUUID(), "private@example.com", "Ada", null))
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
