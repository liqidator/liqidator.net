package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.outbox.PublishingBc;
import java.util.Objects;

import io.namastack.outbox.Outbox;
import net.liqidator.app.shared.messaging.Message;
import net.liqidator.app.shared.messaging.MessagePublisher;

/** Publishes through Namastack Outbox (TECHNOLOGY-023). */
class NamastackMessagePublisher implements MessagePublisher {

	private final Outbox outbox;

	private final BcTransactions transactions;

	NamastackMessagePublisher(Outbox outbox, BcTransactions transactions) {
		this.outbox = outbox;
		this.transactions = transactions;
	}

	@Override
	public void publish(Message message, String orderingKey) {
		Objects.requireNonNull(message.metadata(), "metadata");
		// Namastack only checks that some transaction is open. In the wrong one the
		// message would not be atomic with the business change.
		if (transactions.connection().isEmpty()) {
			throw new IllegalStateException("publishing needs an open transaction of a BC registered as PublishingBc");
		}
		outbox.schedule(message, orderingKey);
	}

}
