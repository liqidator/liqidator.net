package net.liqidator.app.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL container for the whole test JVM (stopped by Testcontainers at exit),
 * provisioned like production.
 */
abstract class UsersDatabaseTest {

	// postgres:18-alpine
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
			"postgres@sha256:160c9d77c84f677c94b26bd4756374f9e5a482a2d225b727776e4d8ad864bf58");

	static {
		POSTGRES.start();
		try {
			var admin = admin();
			admin.sql(new ClassPathResource("db/provision.sql").getContentAsString(StandardCharsets.UTF_8)).update();
			admin.sql("ALTER ROLE users PASSWORD 'users-test'").update();
			admin.sql("ALTER ROLE identity PASSWORD 'identity-test'").update();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@DynamicPropertySource
	static void database(DynamicPropertyRegistry registry) {
		registry.add("liqidator.users.datasource.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("liqidator.users.datasource.username", () -> "users");
		registry.add("liqidator.users.datasource.password", () -> "users-test");
		registry.add("liqidator.identity.datasource.jdbc-url", POSTGRES::getJdbcUrl);
		registry.add("liqidator.identity.datasource.username", () -> "identity");
		registry.add("liqidator.identity.datasource.password", () -> "identity-test");
	}

	static JdbcClient admin() {
		return JdbcClient
			.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
	}

}
