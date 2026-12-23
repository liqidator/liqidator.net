package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.outbox.PublishingBc;
import java.util.List;
import java.util.stream.Collectors;

import io.namastack.outbox.JdbcTableNameResolver;
import io.namastack.outbox.OutboxProperties;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxProcessingGroup;
import io.namastack.outbox.handler.registry.OutboxHandlerRegistry;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;

/**
 * Stops the startup if messages could be lost, stuck or kept too long (TECHNOLOGY-023).
 * Runs after all beans exist, so after the migrations, and before delivery starts.
 */
class OutboxStartupCheck implements SmartInitializingSingleton {

	private final ListableBeanFactory beans;

	private final OutboxHandlerRegistry registry;

	private final OutboxProperties properties;

	private final JdbcTableNameResolver tables;

	private final DataSource outbox;

	private final List<PublishingBc> bcs;

	OutboxStartupCheck(ListableBeanFactory beans, OutboxHandlerRegistry registry, OutboxProperties properties,
			JdbcTableNameResolver tables, DataSource outbox, List<PublishingBc> bcs) {
		this.beans = beans;
		this.registry = registry;
		this.properties = properties;
		this.tables = tables;
		this.outbox = outbox;
		this.bcs = bcs;
	}

	@Override
	public void afterSingletonsInstantiated() {
		require(properties.getProcessingGroups().getEnabled(),
				"namastack.outbox.processing-groups.enabled must be true: one BC's failure would hold back another");
		require(properties.getProcessing().getStopOnFirstFailure(),
				"namastack.outbox.processing.stop-on-first-failure must be true: messages of one key would overtake");
		require(properties.getProcessing().getDeleteCompletedRecords(),
				"namastack.outbox.processing.delete-completed-records must be true: messages may hold personal data");
		handlers();
		tables();
	}

	private void handlers() {
		var annotated = OutboxHandlers.annotated(beans);
		annotated.forEach((method, handler) -> require(
				!handler.id().isBlank() && !handler.processingGroup().equals(OutboxProcessingGroup.DEFAULT),
				"@OutboxHandler needs an explicit id and processingGroup: " + method));
		var explicit = annotated.values().stream().map(OutboxHandler::id).collect(Collectors.toSet());
		registry.findAllHandlerDescriptors()
			.forEach(handler -> require(explicit.contains(handler.getId()),
					"message handlers use @OutboxHandler, not an interface of Namastack: " + handler.getBeanClass()));
	}

	private void tables() {
		var record = tables.getOutboxRecord();
		try {
			for (var table : List.of(record, tables.getOutboxInstance(), tables.getOutboxPartitionAssignment())) {
				JdbcClient.create(outbox).sql("SELECT count(*) FROM " + table + " WHERE false").query().singleValue();
			}
		}
		catch (DataAccessException e) {
			throw new IllegalStateException("the outbox role cannot read the outbox tables", e);
		}
		for (var bc : bcs) {
			var allowed = false;
			try {
				// PostgreSQL's own check; also fails without USAGE on the schema.
				allowed = JdbcClient.create(bc.dataSource())
					.sql("SELECT has_table_privilege(:table, 'INSERT')")
					.param("table", record)
					.query(Boolean.class)
					.single();
			}
			catch (DataAccessException e) {
				throw new IllegalStateException("BC " + bc.name() + " cannot reach " + record, e);
			}
			require(allowed, "BC " + bc.name() + " has no INSERT on " + record);
		}
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

}
