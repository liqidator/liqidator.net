package net.liqidator.app.shared.messaging;

/** Sends messages to other BCs. */
public interface MessagePublisher {

	/**
	 * Saves the message in the open transaction of the calling BC. It is delivered after
	 * the commit, at least once, and not at all after a rollback. Delivery is
	 * asynchronous; its failures never reach the caller.
	 *
	 * <p>
	 * A message that no consumer handles is not stored.
	 * @param orderingKey messages with the same key reach a consuming BC in the order
	 * they were published, normally the id of the aggregate; no personal data, because it
	 * is logged
	 * @throws IllegalStateException if no transaction of a registered BC is open, or
	 * those of two BCs
	 */
	void publish(Message message, String orderingKey);

}
