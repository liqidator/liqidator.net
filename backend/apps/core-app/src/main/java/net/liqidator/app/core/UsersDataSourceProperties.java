package net.liqidator.app.core;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Connection of the Users BC to its own database (prefix
 * {@code liqidator.users.datasource}, TECHNOLOGY-014). All three values are required and
 * differ per environment; there is no default. Bound and validated once at startup: a
 * missing or blank value stops the core before the first connection, and a change needs a
 * restart (TECHNOLOGY-021).
 *
 * <p>
 * Spring keeps an unresolved {@code ${LIQIDATOR_...}} placeholder as literal text instead
 * of failing, so each value also rejects text that starts with <code>${</code>. Further
 * Hikari settings under the same prefix are bound in
 * {@link UsersPersistenceConfiguration} and documented in {@code application.yml}. The
 * {@code @param} texts become the descriptions in the generated configuration metadata,
 * so they are plain sentences without Javadoc tags.
 *
 * @param jdbcUrl PostgreSQL JDBC URL of the database that holds schema users, e.g.
 * jdbc:postgresql://db:5432/liqidator. Required. Changing it points the Users BC at
 * another database, which Flyway migrates at startup. Not sensitive. Environment variable
 * LIQIDATOR_USERS_DB_URL.
 * @param username The Users BC's own database role (users as provisioned by
 * db/provision.sql); it owns schema users and has no grants on other schemas. Required.
 * Not sensitive. Environment variable LIQIDATOR_USERS_DB_USERNAME.
 * @param password Password of that role. Required and secret: supply it from a secret
 * store, never commit it. Rotate it together with the role's password in the database,
 * then restart the core. Must not start with ${, which is read as an unset variable.
 * Environment variable LIQIDATOR_USERS_DB_PASSWORD.
 */
@Validated
@ConfigurationProperties(UsersDataSourceProperties.PREFIX)
record UsersDataSourceProperties(@NotBlank @Pattern(regexp = SET, message = UNSET) String jdbcUrl,
		@NotBlank @Pattern(regexp = SET, message = UNSET) String username,
		@NotBlank @Pattern(regexp = SET, message = UNSET) String password) {

	static final String PREFIX = "liqidator.users.datasource";

	/** Anything but an unresolved placeholder. */
	private static final String SET = "(?!\\$\\{).*";

	private static final String UNSET = "is not set: its environment variable is missing";

	@Override
	public String toString() {
		return "UsersDataSourceProperties[jdbcUrl=" + jdbcUrl + ", username=" + username + ", password=***]";
	}

}
