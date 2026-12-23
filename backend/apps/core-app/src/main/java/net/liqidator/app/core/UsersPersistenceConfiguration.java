package net.liqidator.app.core;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import net.liqidator.app.shared.idempotency.IdempotentOperations;
import net.liqidator.app.shared.idempotency.IdempotentOperationsFactory;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/**
 * TECHNOLOGY-014: the Users BC has its own database role, pool, Flyway run and JPA unit.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(basePackages = UsersPersistenceConfiguration.PERSISTENCE_PACKAGE,
		entityManagerFactoryRef = "usersEntityManagerFactory", transactionManagerRef = "usersTransactionManager")
@EnableConfigurationProperties(UsersDataSourceProperties.class)
class UsersPersistenceConfiguration {

	static final String PERSISTENCE_PACKAGE = "net.liqidator.app.core.users.infrastructure.persistence.jpa";

	@Bean
	HikariDataSource usersDataSource(UsersDataSourceProperties properties, Environment environment) {
		var dataSource = new HikariDataSource();
		// Optional Hikari settings under the same prefix (documented in application.yml).
		// Bound by hand rather than with @ConfigurationProperties, which would put every
		// undocumented Hikari setter into the configuration metadata.
		Binder.get(environment).bind(UsersDataSourceProperties.PREFIX, Bindable.ofInstance(dataSource));
		dataSource.setJdbcUrl(properties.jdbcUrl());
		dataSource.setUsername(properties.username());
		dataSource.setPassword(properties.password());
		// PostgreSQL's error detail quotes the failing row, which holds personal data;
		// without this the driver puts it into exception messages and logs.
		dataSource.addDataSourceProperty("logServerErrorDetail", "false");
		return dataSource;
	}

	@Bean(initMethod = "migrate")
	Flyway usersFlyway(HikariDataSource usersDataSource) {
		return Flyway.configure()
			.dataSource(usersDataSource)
			.defaultSchema("users")
			.createSchemas(false) // provisioned by db/provision.sql; the role cannot
									// create schemas
			.locations("classpath:db/migration/users")
			.load();
	}

	@Bean
	@DependsOn("usersFlyway") // migrate first, then Hibernate validates against the
								// result
	LocalContainerEntityManagerFactoryBean usersEntityManagerFactory(HikariDataSource usersDataSource) {
		var factory = new LocalContainerEntityManagerFactoryBean();
		factory.setPersistenceUnitName("users");
		factory.setDataSource(usersDataSource);
		factory.setPackagesToScan(PERSISTENCE_PACKAGE);
		factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
		// Flyway owns the schema; Hibernate only checks it.
		factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate", "hibernate.default_schema", "users"));
		return factory;
	}

	@Bean
	JpaTransactionManager usersTransactionManager(
			@Qualifier("usersEntityManagerFactory") EntityManagerFactory factory) {
		return new JpaTransactionManager(factory);
	}

	@Bean
	@DependsOn("usersFlyway") // the factory checks that the table exists
	IdempotentOperations usersIdempotentOperations(IdempotentOperationsFactory factory,
			HikariDataSource usersDataSource,
			@Qualifier("usersTransactionManager") JpaTransactionManager transactionManager) {
		return factory.create("users", usersDataSource, transactionManager);
	}

}
