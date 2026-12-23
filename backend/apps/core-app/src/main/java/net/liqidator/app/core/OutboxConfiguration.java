package net.liqidator.app.core;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * TECHNOLOGY-023: the core app owns the outbox schema, because no single BC does. The
 * migrations also grant each publishing BC its right to insert; a new one needs a
 * migration here and a {@code PublishingBc} bean.
 */
@Configuration(proxyBeanMethods = false)
class OutboxConfiguration {

	@Bean(initMethod = "migrate")
	Flyway outboxFlyway(HikariDataSource outboxDataSource) {
		return BcPersistence.flyway("outbox", outboxDataSource);
	}

}
