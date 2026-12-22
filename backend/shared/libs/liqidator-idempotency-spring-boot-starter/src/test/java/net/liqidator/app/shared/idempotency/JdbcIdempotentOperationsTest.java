package net.liqidator.app.shared.idempotency;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The template table and the locking behavior on a real PostgreSQL. */
class JdbcIdempotentOperationsTest {

	// postgres:18-alpine
	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
			"postgres@sha256:160c9d77c84f677c94b26bd4756374f9e5a482a2d225b727776e4d8ad864bf58");

	private static final Duration WAIT_LIMIT = Duration.ofMillis(500);

	private static final IdempotentOperationsFactory FACTORY = new IdempotentOperationsFactory(true, WAIT_LIMIT,
			Clock.systemUTC());

	private static DataSource dataSource;

	private static JdbcClient jdbc;

	private static IdempotentOperations operations;

	private final UUID key = UUID.randomUUID();

	@BeforeAll
	static void start() throws IOException {
		POSTGRES.start();
		dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
		jdbc = JdbcClient.create(dataSource);
		var template = new ClassPathResource("META-INF/liqidator/idempotency_key.sql")
			.getContentAsString(StandardCharsets.UTF_8);
		jdbc.sql("CREATE SCHEMA sample; SET search_path = sample; " + template + "; CREATE TABLE thing (name text)")
			.update();
		operations = FACTORY.create("sample", dataSource, new JdbcTransactionManager(dataSource));
	}

	@BeforeEach
	void clean() {
		jdbc.sql("TRUNCATE sample.thing, sample.idempotency_key").update();
	}

	@Test
	void repeatedRequestReturnsTheFirstResult() {
		var first = operations.execute(request("a"), this::createThing);

		assertThat(operations.execute(request("a"), this::createThing)).isEqualTo(first);
		assertThat(things()).isOne();
	}

	@Test
	void concurrentRequestsRunTheOperationOnce() throws Exception {
		Callable<String> call = () -> operations.execute(request("a"), this::createThing);
		var results = new ArrayList<String>();
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (var result : executor.invokeAll(Collections.nCopies(20, call))) {
				results.add(result.get());
			}
		}

		assertThat(results).hasSize(20).containsOnly(results.getFirst());
		assertThat(things()).isOne();
	}

	@Test
	void aDifferentFingerprintIsRejected() {
		operations.execute(request("a"), this::createThing);

		assertThatThrownBy(() -> operations.execute(request("b"), this::createThing))
			.isInstanceOf(IdempotencyKeyReusedException.class)
			.hasMessageNotContaining(key.toString());
		assertThat(things()).isOne();
	}

	@Test
	void anotherCallerOrOperationIsAnotherRequest() {
		var fingerprint = Fingerprint.of("a");
		operations.execute(new IdempotentRequest("one", "create", key, fingerprint), this::createThing);
		operations.execute(new IdempotentRequest("two", "create", key, fingerprint), this::createThing);
		operations.execute(new IdempotentRequest("one", "other", key, fingerprint), this::createThing);

		assertThat(things()).isEqualTo(3);
	}

	@Test
	void aFailedOperationLeavesNothing() {
		assertThatThrownBy(() -> operations.execute(request("a"), () -> {
			createThing();
			throw new IllegalStateException("rejected");
		})).hasMessage("rejected");
		assertThat(things()).isZero();
		assertThat(keys()).isZero();

		operations.execute(request("a"), this::createThing);
		assertThat(things()).isOne();
	}

	@Test
	void aLostConnectionLeavesNothing() {
		// the database's view of a process that dies before the commit
		assertThatThrownBy(() -> operations.execute(request("a"), () -> {
			var result = createThing();
			var session = jdbc.sql("SELECT pg_backend_pid()").query(Integer.class).single();
			try (var admin = Executors.newSingleThreadExecutor()) { // outside this
																	// transaction
				admin.submit(() -> jdbc.sql("SELECT pg_terminate_backend(?)").param(session).query().singleValue())
					.get();
			}
			catch (Exception e) {
				throw new IllegalStateException("the test could not end the session", e);
			}
			return result;
		})).hasMessageNotContaining("the test could not");
		assertThat(things()).isZero();
		assertThat(keys()).isZero();

		operations.execute(request("a"), this::createThing);
		assertThat(things()).isOne();
	}

	@Test
	void aRunningFirstRequestEndsTheWait() throws Exception {
		var started = new CountDownLatch(1);
		var finish = new CountDownLatch(1);
		Supplier<String> slow = () -> {
			started.countDown();
			await(finish);
			return createThing();
		};
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var first = executor.submit(() -> operations.execute(request("a"), slow));
			try {
				started.await();
				var begin = System.nanoTime();
				assertThatThrownBy(() -> operations.execute(request("a"), this::createThing))
					.isInstanceOf(RequestInProgressException.class);
				assertThat(Duration.ofNanos(System.nanoTime() - begin)).isBetween(WAIT_LIMIT, Duration.ofSeconds(2));
			}
			finally {
				finish.countDown();
			}

			assertThat(operations.execute(request("a"), this::createThing)).isEqualTo(first.get());
		}
		assertThat(things()).isOne();
	}

	@Test
	void theWaitLimitDoesNotReachTheOperation() {
		var inside = operations.execute(request("a"),
				() -> jdbc.sql("SELECT current_setting('lock_timeout')").query(String.class).single());

		assertThat(inside).isEqualTo("0");
	}

	@Test
	void aMissingTableFailsOnCreate() {
		assertThatThrownBy(() -> FACTORY.create("missing", dataSource, new JdbcTransactionManager(dataSource)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("missing.idempotency_key");
	}

	@Test
	void aSchemaNameIsNotSql() {
		assertThatThrownBy(() -> FACTORY.create("a;b", dataSource, new JdbcTransactionManager(dataSource)))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private IdempotentRequest request(String value) {
		return new IdempotentRequest("tester", "create", key, Fingerprint.of(value));
	}

	private String createThing() {
		jdbc.sql("INSERT INTO sample.thing VALUES ('x')").update();
		return UUID.randomUUID().toString();
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private static long things() {
		return jdbc.sql("SELECT count(*) FROM sample.thing").query(Long.class).single();
	}

	private static long keys() {
		return jdbc.sql("SELECT count(*) FROM sample.idempotency_key").query(Long.class).single();
	}

}
