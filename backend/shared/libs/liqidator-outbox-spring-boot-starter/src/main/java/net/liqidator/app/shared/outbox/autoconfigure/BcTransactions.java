package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.outbox.PublishingBc;
import java.sql.Connection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.datasource.ConnectionHolder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Finds the open transaction of a publishing BC on the current thread. */
class BcTransactions {

	private final List<PublishingBc> bcs;

	BcTransactions(List<PublishingBc> bcs) {
		this.bcs = bcs;
	}

	/**
	 * The connection of the open transaction, or empty if no registered BC has one.
	 * @throws IllegalStateException if two BCs have one: the right one would be a guess
	 */
	Optional<Connection> connection() {
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			return Optional.empty();
		}
		var open = bcs.stream()
			.filter(bc -> TransactionSynchronizationManager.getResource(bc.dataSource()) instanceof ConnectionHolder)
			.toList();
		if (open.size() > 1) {
			throw new IllegalStateException(
					"transactions of several BCs are open: " + open.stream().map(PublishingBc::name).toList());
		}
		return open.stream()
			.findFirst()
			.map(bc -> (ConnectionHolder) TransactionSynchronizationManager.getResource(bc.dataSource()))
			.map(ConnectionHolder::getConnection);
	}

}
