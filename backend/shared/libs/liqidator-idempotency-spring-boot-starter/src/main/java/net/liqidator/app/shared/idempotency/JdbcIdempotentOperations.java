package net.liqidator.app.shared.idempotency;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.function.Supplier;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores keys in PostgreSQL. Relies on its default isolation level READ COMMITTED: the
 * select after a conflict sees the row the first transaction has just committed.
 */
class JdbcIdempotentOperations implements IdempotentOperations {

	/** PostgreSQL's SQLSTATE lock_not_available: the lock_timeout has passed. */
	private static final String LOCK_NOT_AVAILABLE = "55P03";

	private final JdbcClient jdbc;

	private final String table;

	private final TransactionTemplate transaction;

	private final Duration waitLimit;

	private final Clock clock;

	// table is already checked to be a plain name, because it becomes part of SQL
	JdbcIdempotentOperations(JdbcClient jdbc, String table, PlatformTransactionManager transactions, Duration waitLimit,
			Clock clock) {
		this.jdbc = jdbc;
		this.table = table;
		this.transaction = new TransactionTemplate(transactions);
		this.waitLimit = waitLimit;
		this.clock = clock;
	}

	@Override
	public String execute(IdempotentRequest request, Supplier<String> operation) {
		return transaction.execute(status -> insert(request) ? run(request, operation) : stored(request));
	}

	/**
	 * True if this is the first request with the key. Waits here while another
	 * transaction with the same key is open.
	 *
	 * <p>
	 * Native SQL (TECHNOLOGY-016 point 6): a plain insert that violates the primary key
	 * aborts the whole PostgreSQL transaction, so the stored result could not be read in
	 * it any more. A second transaction for the key would no longer be atomic with the
	 * business change.
	 */
	private boolean insert(IdempotentRequest request) {
		// The limit is for this statement only; the BC's own statements keep theirs.
		var previous = jdbc.sql("SELECT current_setting('lock_timeout')").query(String.class).single();
		lockTimeout(waitLimit.toMillis() + "ms");
		int inserted;
		try {
			inserted = jdbc
				.sql("INSERT INTO " + table + " (caller, operation, key, fingerprint, created_at)"
						+ " VALUES (:caller, :operation, :key, :fingerprint, :now) ON CONFLICT DO NOTHING")
				.param("caller", request.caller())
				.param("operation", request.operation())
				.param("key", request.key())
				.param("fingerprint", request.fingerprint())
				.param("now", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC))
				.update();
		}
		catch (DataAccessException e) {
			if (e.getMostSpecificCause() instanceof SQLException sql && LOCK_NOT_AVAILABLE.equals(sql.getSQLState())) {
				throw new RequestInProgressException(request.operation(), e);
			}
			throw e;
		}
		lockTimeout(previous);
		return inserted == 1;
	}

	private String run(IdempotentRequest request, Supplier<String> operation) {
		var result = Objects.requireNonNull(operation.get(), "result of " + request.operation());
		jdbc.sql("UPDATE " + table
				+ " SET result = :result WHERE caller = :caller AND operation = :operation AND key = :key")
			.param("result", result)
			.param("caller", request.caller())
			.param("operation", request.operation())
			.param("key", request.key())
			.update();
		return result;
	}

	private String stored(IdempotentRequest request) {
		var first = jdbc
			.sql("SELECT fingerprint, result FROM " + table
					+ " WHERE caller = :caller AND operation = :operation AND key = :key")
			.param("caller", request.caller())
			.param("operation", request.operation())
			.param("key", request.key())
			.query(Stored.class)
			.single();
		if (!first.fingerprint().equals(request.fingerprint())) {
			throw new IdempotencyKeyReusedException(request.operation());
		}
		return first.result();
	}

	/** Until the end of the transaction, or until the next call. */
	private void lockTimeout(String value) {
		jdbc.sql("SELECT set_config('lock_timeout', :value, true)").param("value", value).query(String.class).single();
	}

	private record Stored(String fingerprint, String result) {
	}

}
