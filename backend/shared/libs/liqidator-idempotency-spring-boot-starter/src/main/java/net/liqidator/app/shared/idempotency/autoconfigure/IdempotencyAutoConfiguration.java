package net.liqidator.app.shared.idempotency.autoconfigure;

import java.time.Clock;

import net.liqidator.app.shared.idempotency.IdempotentOperationsFactory;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Provides the {@link IdempotentOperationsFactory}. Each BC creates its own operations
 * with it. Needs the application's {@link Clock} bean.
 */
@AutoConfiguration
@EnableConfigurationProperties(IdempotencyProperties.class)
class IdempotencyAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean
	IdempotentOperationsFactory idempotentOperationsFactory(IdempotencyProperties properties, Clock clock) {
		return new IdempotentOperationsFactory(properties.enabled(), properties.waitLimit(), clock);
	}

}
