package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.outbox.PublishingBc;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.zaxxer.hikari.HikariDataSource;
import io.namastack.outbox.annotation.OutboxHandler;
import net.liqidator.app.shared.messaging.Message;
import net.liqidator.app.shared.messaging.MessageMetadata;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;

/**
 * A small application with two BCs, alpha and beta, that both publish and both handle
 * {@link ThingHappenedV1}. Each has its own role, as in production.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
class OutboxTestApp {

	record ThingHappenedV1(MessageMetadata metadata, String name) implements Message {
	}

	/** What the handlers received, as "bc:name". */
	static final List<String> RECEIVED = new CopyOnWriteArrayList<>();

	static final List<ThingHappenedV1> MESSAGES = new CopyOnWriteArrayList<>();

	/** What a handler does with a message before it counts as received, by "bc:name". */
	static final Map<String, Runnable> BEHAVIOR = new ConcurrentHashMap<>();

	static void handle(String bc, ThingHappenedV1 message) {
		BEHAVIOR.getOrDefault(bc + ":" + message.name(), () -> {
		}).run();
		RECEIVED.add(bc + ":" + message.name());
		MESSAGES.add(message);
	}

	/** The handler objects that received something: one per application instance. */
	static final Set<Object> ALPHA_HANDLERS = ConcurrentHashMap.newKeySet();

	static class AlphaHandler {

		@OutboxHandler(id = "alpha.thing", processingGroup = "alpha")
		public void handle(ThingHappenedV1 message) {
			ALPHA_HANDLERS.add(this);
			OutboxTestApp.handle("alpha", message);
		}

	}

	static class BetaHandler {

		@OutboxHandler(id = "beta.thing", processingGroup = "beta")
		public void handle(ThingHappenedV1 message) {
			OutboxTestApp.handle("beta", message);
		}

	}

	@Bean
	AlphaHandler alphaHandler() {
		return new AlphaHandler();
	}

	@Bean
	BetaHandler betaHandler() {
		return new BetaHandler();
	}

	@Bean
	HikariDataSource alphaDataSource(Environment environment) {
		return pool(environment, "alpha");
	}

	@Bean
	HikariDataSource betaDataSource(Environment environment) {
		return pool(environment, "beta");
	}

	@Bean
	JdbcTransactionManager alphaTransactionManager(@Qualifier("alphaDataSource") HikariDataSource alphaDataSource) {
		return new JdbcTransactionManager(alphaDataSource);
	}

	@Bean
	JdbcTransactionManager betaTransactionManager(@Qualifier("betaDataSource") HikariDataSource betaDataSource) {
		return new JdbcTransactionManager(betaDataSource);
	}

	@Bean
	PublishingBc alpha(@Qualifier("alphaDataSource") HikariDataSource alphaDataSource) {
		return new PublishingBc("alpha", alphaDataSource);
	}

	@Bean
	PublishingBc beta(@Qualifier("betaDataSource") HikariDataSource betaDataSource) {
		return new PublishingBc("beta", betaDataSource);
	}

	private static HikariDataSource pool(Environment environment, String role) {
		var pool = new HikariDataSource();
		pool.setJdbcUrl(environment.getRequiredProperty("liqidator.reliability.outbox.datasource.jdbc-url"));
		pool.setUsername(role);
		pool.setPassword("test");
		pool.setMaximumPoolSize(3);
		return pool;
	}

	static ThingHappenedV1 thing(String name) {
		return new ThingHappenedV1(MessageMetadata.start(UUID.randomUUID(), java.time.Clock.systemUTC()), name);
	}

	static ConfigurableApplicationContext start(String jdbcUrl, String... more) {
		return start(jdbcUrl, app -> {
		}, more);
	}

	/** Fast settings, otherwise as in the core. */
	static ConfigurableApplicationContext start(String jdbcUrl, Consumer<SpringApplicationBuilder> customizer,
			String... more) {
		var arguments = new ArrayList<>(List.of("--liqidator.reliability.outbox.datasource.jdbc-url=" + jdbcUrl,
				"--liqidator.reliability.outbox.datasource.username=outbox",
				"--liqidator.reliability.outbox.datasource.password=test", "--namastack.outbox.jdbc.schema-name=outbox",
				"--namastack.outbox.jdbc.schema-initialization.enabled=false",
				"--namastack.outbox.multicaster.enabled=false", "--namastack.outbox.processing-groups.enabled=true",
				"--namastack.outbox.processing.delete-completed-records=true",
				"--namastack.outbox.polling.fixed.interval=100ms", "--namastack.outbox.retry.max-retries=2",
				"--namastack.outbox.retry.exponential.initial-delay=100ms",
				"--namastack.outbox.instance.heartbeat-interval=200ms",
				"--namastack.outbox.instance.stale-instance-timeout=2s",
				"--namastack.outbox.instance.rebalance-interval=300ms"));
		arguments.addAll(List.of(more));
		var app = new SpringApplicationBuilder(OutboxTestApp.class).web(WebApplicationType.NONE);
		customizer.accept(app);
		return app.run(withoutOverridden(arguments));
	}

	/** Two arguments with one name would become a list. */
	private static String[] withoutOverridden(List<String> arguments) {
		var byName = new java.util.LinkedHashMap<String, String>();
		arguments.forEach(argument -> byName.put(argument.substring(0, argument.indexOf('=')), argument));
		return byName.values().toArray(String[]::new);
	}

	static PostgreSQLContainer database() {
		// postgres:18-alpine
		var postgres = new PostgreSQLContainer(
				"postgres@sha256:160c9d77c84f677c94b26bd4756374f9e5a482a2d225b727776e4d8ad864bf58");
		postgres.start();
		var admin = admin(postgres);
		for (var role : List.of("outbox", "alpha", "beta")) {
			admin.sql("CREATE ROLE %1$s LOGIN PASSWORD 'test'".formatted(role)).update();
			admin.sql("CREATE SCHEMA %1$s AUTHORIZATION %1$s".formatted(role)).update();
		}
		var outbox = as(postgres, "outbox");
		try {
			// The role's search_path starts with the schema of its name.
			outbox
				.sql(new ClassPathResource("schema/postgres/outbox-tables.sql")
					.getContentAsString(StandardCharsets.UTF_8))
				.update();
		}
		catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		for (var bc : List.of("alpha", "beta")) {
			outbox.sql("GRANT USAGE ON SCHEMA outbox TO " + bc).update();
			outbox.sql("GRANT INSERT ON outbox_record TO " + bc).update();
			as(postgres, bc).sql("CREATE TABLE thing (name varchar(100) PRIMARY KEY)").update();
		}
		return postgres;
	}

	static JdbcClient admin(PostgreSQLContainer postgres) {
		return JdbcClient
			.create(new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
	}

	static JdbcClient as(PostgreSQLContainer postgres, String role) {
		return JdbcClient.create(new DriverManagerDataSource(postgres.getJdbcUrl(), role, "test"));
	}

}
