package net.liqidator.app.shared.outbox.autoconfigure;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import net.liqidator.app.shared.messaging.MessagePublisher;
import net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.ThingHappenedV1;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.BEHAVIOR;
import static net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.MESSAGES;
import static net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.RECEIVED;
import static net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.thing;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The guarantees of TECHNOLOGY-023. Every Namastack upgrade must pass this test. */
class OutboxTest {

	static PostgreSQLContainer postgres;

	static ConfigurableApplicationContext app;

	@BeforeAll
	static void start() {
		postgres = OutboxTestApp.database();
		app = OutboxTestApp.start(postgres.getJdbcUrl());
	}

	@AfterAll
	static void stop() {
		app.close();
		postgres.stop();
	}

	@BeforeEach
	void reset() {
		OutboxTestApp.admin(postgres).sql("TRUNCATE outbox.outbox_record, alpha.thing, beta.thing").update();
		RECEIVED.clear();
		MESSAGES.clear();
		OutboxTestApp.ALPHA_HANDLERS.clear();
		BEHAVIOR.clear();
	}

	@Test
	void deliversOnceToEachBcAfterTheCommitAndForgetsTheMessage() {
		var message = thing("a");

		transaction("alpha").executeWithoutResult(status -> {
			save("a");
			publisher().publish(message, "a");
			sleep(300); // several polls
			assertThat(RECEIVED).isEmpty();
		});

		await(() -> stored() == 0);
		assertThat(RECEIVED).containsExactlyInAnyOrder("alpha:a", "beta:a");
		assertThat(MESSAGES).containsOnly(message);
		assertThat(things()).isOne();
	}

	@Test
	void aRollbackLeavesNeitherChangeNorMessage() {
		transaction("alpha").executeWithoutResult(status -> {
			save("a");
			publisher().publish(thing("a"), "a");
			status.setRollbackOnly();
		});

		assertThat(stored()).isZero();
		assertThat(things()).isZero();
	}

	@Test
	void publishingNeedsTheTransactionOfExactlyOneRegisteredBc() {
		assertThatIllegalStateException().isThrownBy(() -> publisher().publish(thing("a"), "a"));

		assertThatIllegalStateException()
			.isThrownBy(() -> transaction("alpha").executeWithoutResult(
					outer -> transaction("beta").executeWithoutResult(inner -> publisher().publish(thing("a"), "a"))))
			.withMessageContaining("alpha", "beta");

		var unregistered = new JdbcTransactionManager(
				new DriverManagerDataSource(postgres.getJdbcUrl(), "alpha", "test"));
		assertThatIllegalStateException().isThrownBy(() -> new TransactionTemplate(unregistered)
			.executeWithoutResult(status -> publisher().publish(thing("a"), "a")));

		assertThat(stored()).isZero();
	}

	@Test
	void aFailedDeliveryIsRepeatedAndKeepsTheOrderOfItsKey() {
		failing("alpha:first", 2);

		publish("alpha", "first", "key");
		publish("alpha", "second", "key");

		await(() -> stored() == 0);
		assertThat(RECEIVED).filteredOn(received -> received.startsWith("alpha"))
			.containsExactly("alpha:first", "alpha:second");
	}

	@ParameterizedTest
	@ValueSource(strings = { "outbox-retry-failed.sql", "outbox-skip-failed.sql" })
	void aMessageThatFailedForGoodHoldsBackOnlyItsBcUntilAnOperatorActs(String script) throws Exception {
		failing("alpha:first", 3); // one attempt and two retries

		publish("alpha", "first", "key");
		publish("alpha", "second", "key");

		await(() -> countWhere("status = 'FAILED'") == 1 && RECEIVED.contains("beta:second"));
		sleep(500);
		assertThat(RECEIVED).containsExactly("beta:first", "beta:second");

		var id = outbox().sql("SELECT id FROM outbox_record WHERE status = 'FAILED'").query(String.class).single();
		outbox()
			.sql(new ClassPathResource("META-INF/liqidator/" + script).getContentAsString(StandardCharsets.UTF_8)
				.replace(":'id'", "'" + id + "'"))
			.update();

		await(() -> stored() == 0);
		assertThat(RECEIVED).filteredOn(received -> received.startsWith("alpha"))
			.containsExactlyElementsOf(
					script.contains("retry") ? List.of("alpha:first", "alpha:second") : List.of("alpha:second"));
	}

	@Test
	void aSecondInstanceSharesTheWork() {
		try (var second = OutboxTestApp.start(postgres.getJdbcUrl())) {
			sleep(1000); // both have their partitions
			IntStream.range(0, 100).forEach(i -> publish("alpha", "m" + i, "key" + i));

			await(() -> stored() == 0);
		}
		assertThat(RECEIVED).hasSize(200).doesNotHaveDuplicates();
		assertThat(OutboxTestApp.ALPHA_HANDLERS).hasSize(2);
	}

	@Test
	void aMessageOfAKilledProcessIsDelivered() throws Exception {
		app.close();
		try {
			var process = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-cp",
					System.getProperty("java.class.path"), PublishAndDie.class.getName(), postgres.getJdbcUrl())
				.redirectErrorStream(true)
				.redirectOutput(File.createTempFile("publish-and-die", ".log"))
				.start();
			assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
			assertThat(process.exitValue()).isEqualTo(42);
			assertThat(stored()).isEqualTo(2);
		}
		finally {
			app = OutboxTestApp.start(postgres.getJdbcUrl());
		}

		await(() -> stored() == 0);
		assertThat(RECEIVED).containsExactlyInAnyOrder("alpha:survivor", "beta:survivor");
	}

	@ParameterizedTest
	@ValueSource(strings = { "SELECT count(*) FROM outbox.outbox_record", "DELETE FROM outbox.outbox_record",
			"UPDATE outbox.outbox_record SET status = 'NEW'", "SELECT count(*) FROM outbox.outbox_instance",
			"SELECT count(*) FROM beta.thing" })
	void aBcCanOnlyInsertMessages(String sql) {
		assertThatThrownBy(() -> OutboxTestApp.as(postgres, "alpha").sql(sql).query().listOfRows())
			.isInstanceOf(DataAccessException.class)
			.cause()
			.hasMessageContaining("permission denied");
	}

	@Test
	void namastacksOwnWorkIsATransactionToo() {
		var template = app.getBean("outboxTransactionTemplate", TransactionTemplate.class);
		var jdbc = app.getBean("outboxJdbcTemplate",
				org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate.class);

		template.executeWithoutResult(status -> {
			jdbc.getJdbcTemplate()
				.update("INSERT INTO outbox.outbox_partition (partition_number, updated_at) VALUES (100000, now())");
			status.setRollbackOnly();
		});

		assertThat(outbox().sql("SELECT count(*) FROM outbox_partition WHERE partition_number = 100000")
			.query(Long.class)
			.single()).isZero();
	}

	private static void failing(String received, int times) {
		var left = new AtomicInteger(times);
		BEHAVIOR.put(received, () -> {
			if (left.getAndDecrement() > 0) {
				throw new IllegalStateException("not yet");
			}
		});
	}

	private static void publish(String bc, String name, String key) {
		transaction(bc).executeWithoutResult(status -> publisher().publish(thing(name), key));
	}

	private static void save(String name) {
		JdbcClient.create(app.getBean("alphaDataSource", javax.sql.DataSource.class))
			.sql("INSERT INTO thing VALUES (?)")
			.param(name)
			.update();
	}

	private static long things() {
		return OutboxTestApp.as(postgres, "alpha").sql("SELECT count(*) FROM thing").query(Long.class).single();
	}

	private static long stored() {
		return countWhere("true");
	}

	private static long countWhere(String condition) {
		return outbox().sql("SELECT count(*) FROM outbox_record WHERE " + condition).query(Long.class).single();
	}

	private static JdbcClient outbox() {
		return OutboxTestApp.as(postgres, "outbox");
	}

	private static MessagePublisher publisher() {
		return app.getBean(MessagePublisher.class);
	}

	private static TransactionTemplate transaction(String bc) {
		return new TransactionTemplate(app.getBean(bc + "TransactionManager", PlatformTransactionManager.class));
	}

	private static void await(BooleanSupplier condition) {
		var end = System.nanoTime() + Duration.ofSeconds(15).toNanos();
		while (!condition.getAsBoolean()) {
			assertThat(System.nanoTime()).as("still waiting, received " + RECEIVED).isLessThan(end);
			sleep(50);
		}
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

}
