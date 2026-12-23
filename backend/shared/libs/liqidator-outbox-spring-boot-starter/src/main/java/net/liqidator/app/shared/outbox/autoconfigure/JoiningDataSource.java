package net.liqidator.app.shared.outbox.autoconfigure;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * Gives Namastack the connection of the open BC transaction, so that a message is saved
 * or rolled back together with the business change. Without one (polling, coordination)
 * it gives a connection of the outbox role.
 *
 * <p>
 * Two transactions of one BC, one after the other inside a transaction of another BC, are
 * not supported; TECHNOLOGY-014 forbids such nesting.
 */
class JoiningDataSource extends DelegatingDataSource {

	private final BcTransactions transactions;

	JoiningDataSource(DataSource outbox, BcTransactions transactions) {
		super(outbox);
		this.transactions = transactions;
	}

	@Override
	public Connection getConnection() throws SQLException {
		var joined = transactions.connection();
		// The BC's transaction manager closes the connection, not Namastack.
		return joined.isPresent() ? new SingleConnectionDataSource(joined.get(), true).getConnection()
				: super.getConnection();
	}

}
