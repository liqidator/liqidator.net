package net.liqidator.app.shared.outbox;

import javax.sql.DataSource;

/**
 * Registers a BC that publishes messages, as a bean. Its database role needs
 * {@code USAGE} on the outbox schema and {@code INSERT} on {@code outbox_record}
 * (TECHNOLOGY-023).
 *
 * @param name for error messages
 * @param dataSource the one its transaction manager uses
 */
public record PublishingBc(String name, DataSource dataSource) {
}
