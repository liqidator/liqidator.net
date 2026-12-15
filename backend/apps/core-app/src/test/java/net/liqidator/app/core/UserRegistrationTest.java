package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import net.liqidator.app.core.users.UsersFacade;
import net.liqidator.app.core.users.internal.application.UserRepository;
import net.liqidator.app.core.users.internal.domain.User;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
class UserRegistrationTest {
    // postgres:18-alpine
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            "postgres@sha256:160c9d77c84f677c94b26bd4756374f9e5a482a2d225b727776e4d8ad864bf58");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        POSTGRES.start();
        var admin = admin();
        admin.sql(new ClassPathResource("db/provision.sql").getContentAsString(StandardCharsets.UTF_8)).update();
        admin.sql("ALTER ROLE users PASSWORD 'users-test'").update();
        registry.add("liqidator.users.datasource.jdbc-url", POSTGRES::getJdbcUrl);
        registry.add("liqidator.users.datasource.username", () -> "users");
        registry.add("liqidator.users.datasource.password", () -> "users-test");
    }

    @AfterAll static void stop() { POSTGRES.stop(); }

    @Autowired UsersFacade users;
    @Autowired UserRepository repository;

    @Test void theAdapterMapsEveryField() {
        var registrationId = UUID.randomUUID();
        var user = User.register("map@example.com", null, "Lovelace");

        assertThat(repository.insertOrFind(registrationId, user)).isEqualTo(user.id());
        var row = admin().sql("SELECT * FROM users.app_user WHERE id = ?").param(user.id()).query().singleRow();
        assertThat(row).containsEntry("registration_id", registrationId).containsEntry("email", "map@example.com")
                .containsEntry("first_name", null).containsEntry("last_name", "Lovelace");
    }

    @Test void anIntegrityErrorThatIsNotARetryIsRethrown() {
        var user = User.register("twice@example.com", null, null);
        repository.insertOrFind(UUID.randomUUID(), user);

        assertThatThrownBy(() -> repository.insertOrFind(UUID.randomUUID(), user)) // same userId, new registration
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(countByEmail("twice@example.com")).isOne();
    }

    @Test void startupFailsWhenTheSchemaDoesNotMatchTheEntity() {
        admin().sql("ALTER TABLE users.app_user RENAME COLUMN last_name TO surname").update();
        try {
            assertThatThrownBy(() -> new SpringApplicationBuilder(CoreApplication.class).run(
                    "--liqidator.users.datasource.jdbc-url=" + POSTGRES.getJdbcUrl(),
                    "--liqidator.users.datasource.username=users",
                    "--liqidator.users.datasource.password=users-test"))
                    .rootCause().hasMessageContaining("missing column [last_name]");
        } finally {
            admin().sql("ALTER TABLE users.app_user RENAME COLUMN surname TO last_name").update();
        }
    }

    @Test void storesTheProfileUnderAGeneratedUserId() {
        var userId = users.register(UUID.randomUUID(), " ada@example.com ", "Ada", null);

        var row = admin().sql("SELECT email, first_name, last_name FROM users.app_user WHERE id = ?")
                .param(userId).query().singleRow();
        assertThat(row).containsEntry("email", "ada@example.com").containsEntry("first_name", "Ada")
                .containsEntry("last_name", null);
    }

    @Test void usersMayShareAnEmail() {
        var first = users.register(UUID.randomUUID(), "shared@example.com", null, null);
        var second = users.register(UUID.randomUUID(), "shared@example.com", null, null);

        assertThat(second).isNotEqualTo(first);
        assertThat(countByEmail("shared@example.com")).isEqualTo(2);
    }

    @Test void aRetryReturnsTheFirstUserUnchanged() {
        var registrationId = UUID.randomUUID();
        var first = users.register(registrationId, "retry@example.com", "First", null);

        assertThat(users.register(registrationId, "changed@example.com", "Second", null)).isEqualTo(first);
        assertThat(countByEmail("retry@example.com")).isOne();
        assertThat(countByEmail("changed@example.com")).isZero();
    }

    @Test void concurrentRegistrationsCreateOneUser() throws Exception {
        var registrationId = UUID.randomUUID();
        Callable<UUID> register = () -> users.register(registrationId, "race@example.com", null, null);
        var ids = new ArrayList<UUID>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (var result : executor.invokeAll(java.util.Collections.nCopies(20, register))) {
                ids.add(result.get());
            }
        }

        assertThat(ids).hasSize(20).containsOnly(ids.getFirst());
        assertThat(countByEmail("race@example.com")).isOne();
    }

    @Test void invalidInputStoresNothing() {
        var before = count();

        assertThatThrownBy(() -> users.register(UUID.randomUUID(), "not-an-address", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> users.register(null, "a@example.com", null, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(count()).isEqualTo(before);
    }

    @Test void theUsersRoleCannotReadAnotherSchema() {
        admin().sql("CREATE SCHEMA identity; CREATE TABLE identity.secret (value text)").update();
        var asUsers = JdbcClient.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), "users", "users-test"));

        assertThatThrownBy(() -> asUsers.sql("SELECT * FROM identity.secret").query().listOfRows())
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        e -> assertThat(e.getSQLState()).isEqualTo("42501")); // insufficient_privilege
    }

    private static JdbcClient admin() {
        return JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    private static long count() {
        return admin().sql("SELECT count(*) FROM users.app_user").query(Long.class).single();
    }

    private static long countByEmail(String email) {
        return admin().sql("SELECT count(*) FROM users.app_user WHERE email = ?").param(email).query(Long.class).single();
    }
}
