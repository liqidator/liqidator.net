package net.liqidator.app.shared.idempotency;

import java.time.Clock;
import java.time.Duration;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Creates the {@link IdempotentOperations} of a BC. The BC's persistence configuration
 * names its own schema, data source and transaction manager, because nothing about a BC
 * is guessed (ARCHITECTURE-015).
 */
public final class IdempotentOperationsFactory {

	private static final Pattern SCHEMA = Pattern.compile("[a-z_][a-z0-9_]*");

	private final boolean enabled;

	private final Duration waitLimit;

	private final Clock clock;

	public IdempotentOperationsFactory(boolean enabled, Duration waitLimit, Clock clock) {
		this.enabled = enabled;
		this.waitLimit = waitLimit;
		this.clock = clock;
	}

	/**
	 * Call after the BC's migrations have run.
	 * @param transactions the manager whose transactions use {@code dataSource}
	 * @throws IllegalStateException if idempotency is switched off, or if the table
	 * {@code idempotency_key} is missing or not usable by the BC's role. Both stop the
	 * startup instead of running without protection.
	 * @throws IllegalArgumentException if the schema is not a plain lower-case name
	 */
	public IdempotentOperations create(String schema, DataSource dataSource, PlatformTransactionManager transactions) {
		if (!SCHEMA.matcher(schema).matches()) {
			throw new IllegalArgumentException("not a schema name: " + schema);
		}
		if (!enabled) {
			throw new IllegalStateException("schema " + schema
					+ " has idempotent operations, but liqidator.reliability.idempotency.enabled is false");
		}
		var table = schema + ".idempotency_key";
		var jdbc = JdbcClient.create(dataSource);
		var usable = jdbc.sql("""
				SELECT CASE WHEN to_regclass(:table) IS NULL THEN false
				ELSE has_table_privilege(to_regclass(:table), 'SELECT')
				AND has_table_privilege(to_regclass(:table), 'INSERT')
				AND has_table_privilege(to_regclass(:table), 'UPDATE') END""")
			.param("table", table)
			.query(Boolean.class)
			.single();
		if (!usable) {
			throw new IllegalStateException("table " + table + " is missing or not usable by this role");
		}
		return new JdbcIdempotentOperations(jdbc, table, transactions, waitLimit, clock);
	}

}
