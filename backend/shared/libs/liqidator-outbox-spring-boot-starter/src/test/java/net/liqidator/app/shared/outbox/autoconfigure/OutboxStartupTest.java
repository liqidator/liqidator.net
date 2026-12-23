package net.liqidator.app.shared.outbox.autoconfigure;

import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import io.namastack.outbox.handler.OutboxTypedHandler;
import net.liqidator.app.shared.outbox.autoconfigure.OutboxTestApp.ThingHappenedV1;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unsafe settings stop the startup instead of weakening the guarantee. */
class OutboxStartupTest {

	static PostgreSQLContainer postgres;

	@BeforeAll
	static void start() {
		postgres = OutboxTestApp.database();
	}

	@AfterAll
	static void stop() {
		postgres.stop();
	}

	static class NoId {

		@OutboxHandler(processingGroup = "alpha")
		public void handle(ThingHappenedV1 message) {
		}

	}

	static class NoGroup {

		@OutboxHandler(id = "no.group")
		public void handle(ThingHappenedV1 message) {
		}

	}

	static class ByInterface implements OutboxTypedHandler<ThingHappenedV1> {

		@Override
		public void handle(ThingHappenedV1 message, OutboxRecordMetadata metadata) {
		}

	}

	@ParameterizedTest
	@CsvSource({ "namastack.outbox.enabled=false,namastack.outbox.enabled is false",
			"namastack.outbox.processing-groups.enabled=false,processing-groups.enabled must be true",
			"namastack.outbox.processing.stop-on-first-failure=false,stop-on-first-failure must be true",
			"namastack.outbox.processing.delete-completed-records=false,delete-completed-records must be true",
			"namastack.outbox.jdbc.schema-name=missing,cannot read the outbox tables",
			"liqidator.reliability.outbox.datasource.password=${UNSET_IN_TEST},its environment variable is missing" })
	void anUnsafeSettingStopsTheStartup(String setting, String message) {
		assertFails(message, () -> OutboxTestApp.start(postgres.getJdbcUrl(), "--" + setting));
	}

	@Test
	void aHandlerWithoutExplicitIdOrGroupStopsTheStartup() {
		for (var handler : new Class<?>[] { NoId.class, NoGroup.class }) {
			assertFails("needs an explicit id and processingGroup",
					() -> OutboxTestApp.start(postgres.getJdbcUrl(), app -> app.sources(handler)));
		}
		assertFails("not an interface of Namastack",
				() -> OutboxTestApp.start(postgres.getJdbcUrl(), app -> app.sources(ByInterface.class)));
	}

	@Test
	void aMissingGrantStopsTheStartup() {
		var outbox = OutboxTestApp.as(postgres, "outbox");
		outbox.sql("REVOKE INSERT ON outbox_record FROM beta").update();
		try {
			assertFails("BC beta has no INSERT", () -> OutboxTestApp.start(postgres.getJdbcUrl()));
			outbox.sql("REVOKE USAGE ON SCHEMA outbox FROM beta").update();
			assertFails("BC beta cannot reach", () -> OutboxTestApp.start(postgres.getJdbcUrl()));
		}
		finally {
			outbox.sql("GRANT USAGE ON SCHEMA outbox TO beta").update();
			outbox.sql("GRANT INSERT ON outbox_record TO beta").update();
		}
	}

	@Test
	void offIsAllowedWhenNothingNeedsTheOutbox() {
		new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(OutboxAutoConfiguration.class))
			.withPropertyValues("namastack.outbox.enabled=false")
			.run(context -> assertThat(context).hasNotFailed());
	}

	private static void assertFails(String message, Runnable start) {
		assertThatThrownBy(start::run)
			.satisfies(e -> assertThat(org.assertj.core.util.Throwables.getStackTrace(e)).contains(message));
	}

}
