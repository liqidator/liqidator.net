package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.messaging.MessagePublisher;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** A process that is killed right after the commit, before anything is delivered. */
final class PublishAndDie {

	private PublishAndDie() {
	}

	public static void main(String[] args) {
		var app = OutboxTestApp.start(args[0], "--namastack.outbox.polling.fixed.interval=1h");
		var transaction = new TransactionTemplate(
				app.getBean("alphaTransactionManager", PlatformTransactionManager.class));
		transaction.executeWithoutResult(
				status -> app.getBean(MessagePublisher.class).publish(OutboxTestApp.thing("survivor"), "survivor"));
		Runtime.getRuntime().halt(42);
	}

}
