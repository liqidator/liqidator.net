package net.liqidator.app.shared.outbox.autoconfigure;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Connection of the outbox's own database role (TECHNOLOGY-023), used to deliver messages
 * and to migrate the schema. BCs publish through their own connections. Bound and
 * validated once at startup; a change needs a restart.
 *
 * @param jdbcUrl PostgreSQL JDBC URL. Required. Must be the database of the publishing
 * BCs, because messages are saved in their transactions. Not sensitive. Environment
 * variable LIQIDATOR_OUTBOX_DB_URL.
 * @param username The database role that owns schema outbox (outbox as provisioned by
 * db/provision.sql). Required. Not sensitive. Environment variable
 * LIQIDATOR_OUTBOX_DB_USERNAME.
 * @param password Password of that role. Required and secret: supply it from a secret
 * store, never commit it. Undelivered messages, which may hold personal data, can be read
 * with it. Must not start with ${, which is read as an unset variable. Environment
 * variable LIQIDATOR_OUTBOX_DB_PASSWORD.
 */
@Validated
@ConfigurationProperties("liqidator.reliability.outbox.datasource")
record OutboxDataSourceProperties(@NotBlank @Pattern(regexp = SET, message = UNSET) String jdbcUrl,
		@NotBlank @Pattern(regexp = SET, message = UNSET) String username,
		@NotBlank @Pattern(regexp = SET, message = UNSET) String password) {

	/** Anything but an unresolved placeholder, which Spring keeps as literal text. */
	private static final String SET = "(?!\\$\\{).*";

	private static final String UNSET = "is not set: its environment variable is missing";

	@Override
	public String toString() {
		return "OutboxDataSourceProperties[jdbcUrl=" + jdbcUrl + ", username=" + username + ", password=***]";
	}

}
