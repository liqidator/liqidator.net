package net.liqidator.app.core;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import net.liqidator.app.shared.outbox.PublishingBc;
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
 * TECHNOLOGY-014: the Identity BC has its own database role, pool, Flyway run and JPA
 * unit.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaRepositories(basePackages = IdentityPersistenceConfiguration.PERSISTENCE_PACKAGE,
		entityManagerFactoryRef = "identityEntityManagerFactory", transactionManagerRef = "identityTransactionManager")
@EnableConfigurationProperties(IdentityDataSourceProperties.class)
class IdentityPersistenceConfiguration {

	static final String PERSISTENCE_PACKAGE = "net.liqidator.app.core.identity.infrastructure.persistence.jpa";

	@Bean
	HikariDataSource identityDataSource(IdentityDataSourceProperties properties, Environment environment) {
		return BcPersistence.dataSource(IdentityDataSourceProperties.PREFIX, environment, properties.jdbcUrl(),
				properties.username(), properties.password());
	}

	@Bean(initMethod = "migrate")
	Flyway identityFlyway(HikariDataSource identityDataSource) {
		return BcPersistence.flyway("identity", identityDataSource);
	}

	@Bean
	@DependsOn("identityFlyway") // migrate first, then Hibernate validates against the
									// result
	LocalContainerEntityManagerFactoryBean identityEntityManagerFactory(HikariDataSource identityDataSource) {
		return BcPersistence.entityManagerFactory("identity", PERSISTENCE_PACKAGE, identityDataSource);
	}

	@Bean
	JpaTransactionManager identityTransactionManager(
			@Qualifier("identityEntityManagerFactory") EntityManagerFactory factory) {
		return new JpaTransactionManager(factory);
	}

	/** Identity publishes messages in its own transactions (TECHNOLOGY-023). */
	@Bean
	PublishingBc identityPublishing(HikariDataSource identityDataSource) {
		return new PublishingBc("identity", identityDataSource);
	}

}
