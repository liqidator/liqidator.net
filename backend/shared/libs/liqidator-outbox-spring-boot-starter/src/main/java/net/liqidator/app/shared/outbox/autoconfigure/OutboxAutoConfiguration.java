package net.liqidator.app.shared.outbox.autoconfigure;

import net.liqidator.app.shared.outbox.PublishingBc;
import java.util.List;

import com.zaxxer.hikari.HikariDataSource;
import io.namastack.outbox.JdbcTableNameResolver;
import io.namastack.outbox.Outbox;
import io.namastack.outbox.OutboxProperties;
import io.namastack.outbox.config.JdbcOutboxAutoConfiguration;
import io.namastack.outbox.handler.registry.OutboxHandlerRegistry;
import net.liqidator.app.shared.messaging.MessagePublisher;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Connects Namastack Outbox to the transactions of the BCs (TECHNOLOGY-023). The
 * application migrates the outbox schema with the bean {@code outboxDataSource} and
 * declares one {@link PublishingBc} per publishing BC.
 */
@AutoConfiguration(before = JdbcOutboxAutoConfiguration.class)
class OutboxAutoConfiguration {

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnProperty(name = "namastack.outbox.enabled", havingValue = "true", matchIfMissing = true)
	@EnableConfigurationProperties(OutboxDataSourceProperties.class)
	static class Enabled {

		@Bean
		HikariDataSource outboxDataSource(OutboxDataSourceProperties properties) {
			var dataSource = new HikariDataSource();
			dataSource.setPoolName("outbox");
			dataSource.setJdbcUrl(properties.jdbcUrl());
			dataSource.setUsername(properties.username());
			dataSource.setPassword(properties.password());
			// PostgreSQL's error detail quotes the failing row, which may hold personal
			// data.
			dataSource.addDataSourceProperty("logServerErrorDetail", "false");
			return dataSource;
		}

		@Bean
		BcTransactions outboxBcTransactions(List<PublishingBc> bcs) {
			return new BcTransactions(bcs);
		}

		// These two names replace Namastack's own beans.
		@Bean(name = "outboxJdbcTemplate", autowireCandidate = false)
		NamedParameterJdbcTemplate outboxJdbcTemplate(@Qualifier("outboxDataSource") HikariDataSource outboxDataSource,
				BcTransactions transactions) {
			return new NamedParameterJdbcTemplate(new JoiningDataSource(outboxDataSource, transactions));
		}

		@Bean(name = "outboxTransactionTemplate", autowireCandidate = false)
		TransactionTemplate outboxTransactionTemplate(ListableBeanFactory beans, BcTransactions transactions) {
			// The same DataSource object as the template above, or its statements would
			// run outside this transaction.
			var jdbc = beans.getBean("outboxJdbcTemplate", NamedParameterJdbcTemplate.class);
			return new JoiningTransactionTemplate((JoiningDataSource) jdbc.getJdbcTemplate().getDataSource(),
					transactions);
		}

		@Bean
		MessagePublisher messagePublisher(Outbox outbox, BcTransactions transactions) {
			return new NamastackMessagePublisher(outbox, transactions);
		}

		@Bean
		OutboxStartupCheck outboxStartupCheck(ListableBeanFactory beans, OutboxHandlerRegistry registry,
				OutboxProperties properties, JdbcTableNameResolver tables,
				@Qualifier("outboxDataSource") HikariDataSource outboxDataSource, List<PublishingBc> bcs) {
			return new OutboxStartupCheck(beans, registry, properties, tables, outboxDataSource, bcs);
		}

	}

	@Configuration(proxyBeanMethods = false)
	@ConditionalOnProperty(name = "namastack.outbox.enabled", havingValue = "false")
	static class Disabled {

		/** Off must never mean that messages are silently not delivered. */
		@Bean
		SmartInitializingSingleton outboxNotNeededCheck(ListableBeanFactory beans) {
			return () -> {
				if (beans.getBeanNamesForType(PublishingBc.class).length > 0
						|| !OutboxHandlers.annotated(beans).isEmpty()) {
					throw new IllegalStateException(
							"namastack.outbox.enabled is false, but the application publishes or handles messages");
				}
			};
		}

	}

}
