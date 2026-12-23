package net.liqidator.app.shared.outbox.autoconfigure;

import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs Namastack's work in the open BC transaction, whose commit and rollback stay with
 * the BC, or otherwise in a transaction of the outbox role.
 */
class JoiningTransactionTemplate extends TransactionTemplate {

	private final transient BcTransactions transactions;

	JoiningTransactionTemplate(JoiningDataSource dataSource, BcTransactions transactions) {
		super(new DataSourceTransactionManager(dataSource));
		this.transactions = transactions;
	}

	@Override
	public <T> T execute(TransactionCallback<T> action) {
		return transactions.connection().isPresent() ? action.doInTransaction(new SimpleTransactionStatus(false))
				: super.execute(action);
	}

}
