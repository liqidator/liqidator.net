package net.liqidator.app.shared.messaging;

/**
 * An event or a command sent from one BC to another (TECHNOLOGY-023). Implementations are
 * immutable records with the major version in their name, such as
 * {@code UserRegisteredV1}. The class name is stored with undelivered messages, so it is
 * not renamed or moved while any exist.
 */
public interface Message {

	MessageMetadata metadata();

}
