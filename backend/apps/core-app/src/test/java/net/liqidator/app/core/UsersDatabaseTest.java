package net.liqidator.app.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL and one mail container for the whole test JVM (stopped by Testcontainers
 * at exit), provisioned like production.
 */
abstract class UsersDatabaseTest {

	// postgres:18-alpine
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
			"postgres@sha256:160c9d77c84f677c94b26bd4756374f9e5a482a2d225b727776e4d8ad864bf58");

	// v1.35.1. All contexts share it like the database, because each delivers the
	// messages
	// of all.
	static final GenericContainer<?> MAILPIT = new GenericContainer<>(
			"axllent/mailpit@sha256:1f1a10999bb1ff72519f4d2693b1e08d878dd90f3beeb6abb5ecf1889f960721")
		.withEnv("MP_ENABLE_CHAOS", "true")
		.withExposedPorts(1025, 8025)
		.waitingFor(Wait.forHttp("/readyz").forPort(8025));

	static {
		MAILPIT.start();
		POSTGRES.start();
		try {
			var admin = admin();
			admin.sql(new ClassPathResource("db/provision.sql").getContentAsString(StandardCharsets.UTF_8)).update();
			admin.sql("ALTER ROLE users PASSWORD 'users-test'").update();
			admin.sql("ALTER ROLE identity PASSWORD 'identity-test'").update();
			admin.sql("ALTER ROLE outbox PASSWORD 'outbox-test'").update();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * What a start of the core needs besides src/test/resources/application.properties.
	 */
	static Map<String, String> settings() {
		var settings = new HashMap<String, String>();
		for (var entry : Map
			.of("users", "liqidator.users", "identity", "liqidator.identity", "outbox", "liqidator.reliability.outbox")
			.entrySet()) {
			settings.put(entry.getValue() + ".datasource.jdbc-url", POSTGRES.getJdbcUrl());
			settings.put(entry.getValue() + ".datasource.username", entry.getKey());
			settings.put(entry.getValue() + ".datasource.password", entry.getKey() + "-test");
		}
		settings.put("spring.mail.host", MAILPIT.getHost());
		settings.put("spring.mail.port", String.valueOf(MAILPIT.getMappedPort(1025)));
		return settings;
	}

	@DynamicPropertySource
	static void settings(DynamicPropertyRegistry registry) {
		settings().forEach((name, value) -> registry.add(name, () -> value));
	}

	static JdbcClient admin() {
		return JdbcClient
			.create(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
	}

}
