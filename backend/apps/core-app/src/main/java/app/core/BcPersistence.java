package app.core;

import java.util.Map;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/**
 * What the persistence of every BC has in common (TECHNOLOGY-014). Each BC still has its
 * own role, pool, Flyway run, JPA unit and transaction manager, declared in its own
 * configuration class.
 */
final class BcPersistence {

	/** Pattern of a set value: anything but a placeholder that Spring left unresolved. */
	static final String SET = "(?!\\$\\{).*";

	static final String UNSET = "is not set: its environment variable is missing";

	private BcPersistence() {
	}

	/**
	 * @param prefix configuration prefix; further Hikari settings under it are applied
	 * too (documented in application.yml)
	 */
	static HikariDataSource dataSource(String prefix, Environment environment, String jdbcUrl, String username,
			String password) {
		var dataSource = new HikariDataSource();
		// Bound by hand rather than with @ConfigurationProperties, which would put every
		// undocumented Hikari setter into the configuration metadata.
		Binder.get(environment).bind(prefix, Bindable.ofInstance(dataSource));
		dataSource.setJdbcUrl(jdbcUrl);
		dataSource.setUsername(username);
		dataSource.setPassword(password);
		// PostgreSQL's error detail quotes the failing row, which holds personal data;
		// without this the driver puts it into exception messages and logs.
		dataSource.addDataSourceProperty("logServerErrorDetail", "false");
		return dataSource;
	}

	/** Migrations of a schema, in {@code db/migration/<schema>} of the BC. */
	static Flyway flyway(String schema, HikariDataSource dataSource) {
		return Flyway.configure()
			.dataSource(dataSource)
			.defaultSchema(schema)
			.createSchemas(false) // provisioned by db/provision.sql; the role cannot
									// create schemas
			.locations("classpath:db/migration/" + schema)
			.load();
	}

	static LocalContainerEntityManagerFactoryBean entityManagerFactory(String schema, String entityPackage,
			HikariDataSource dataSource) {
		var factory = new LocalContainerEntityManagerFactoryBean();
		factory.setPersistenceUnitName(schema);
		factory.setDataSource(dataSource);
		factory.setPackagesToScan(entityPackage);
		factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
		// Flyway owns the schema; Hibernate only checks it.
		factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate", "hibernate.default_schema", schema));
		return factory;
	}

}
