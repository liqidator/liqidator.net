package net.liqidator.app.core;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import net.liqidator.app.shared.idempotency.IdempotentOperations;
import net.liqidator.app.shared.idempotency.IdempotentOperationsFactory;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;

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
		return BcPersistence.dataSource(UsersDataSourceProperties.PREFIX, environment, properties.jdbcUrl(),
				properties.username(), properties.password());
	}

	@Bean(initMethod = "migrate")
	Flyway usersFlyway(HikariDataSource usersDataSource) {
		return BcPersistence.flyway("users", usersDataSource);
	}

	@Bean
	@DependsOn("usersFlyway") // migrate first, then Hibernate validates against the
								// result
	LocalContainerEntityManagerFactoryBean usersEntityManagerFactory(HikariDataSource usersDataSource) {
		return BcPersistence.entityManagerFactory("users", PERSISTENCE_PACKAGE, usersDataSource);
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
