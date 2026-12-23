package net.liqidator.app.shared.messaging;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * What every message carries besides its content.
 *
 * @param messageId created once by the publisher; the same on every redelivery
 * @param correlationId the business process the message belongs to; not a trace id
 * @param causationId the message that caused this one, or null
 * @param occurredAt when the publisher created it
 */
public record MessageMetadata(UUID messageId, UUID correlationId, UUID causationId, Instant occurredAt) {

	public MessageMetadata {
		Objects.requireNonNull(messageId, "messageId");
		Objects.requireNonNull(correlationId, "correlationId");
		Objects.requireNonNull(occurredAt, "occurredAt");
	}

	/** Metadata of a message that no other message caused. */
	public static MessageMetadata start(UUID correlationId, Clock clock) {
		return new MessageMetadata(UUID.randomUUID(), correlationId, null, clock.instant());
	}

}
