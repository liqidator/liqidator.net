package net.liqidator.app.shared.idempotency.autoconfigure;

import java.time.Clock;
import java.time.Duration;

import net.liqidator.app.shared.idempotency.IdempotentOperationsFactory;
import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;

import org.springframework.boot.autoconfigure.AutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyAutoConfigurationTest {

	private final ApplicationContextRunner context = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(IdempotencyAutoConfiguration.class))
		.withBean(Clock.class, Clock::systemUTC);

	@Test
	void isFoundBySpringBoot() {
		assertThat(ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()))
			.contains(IdempotencyAutoConfiguration.class.getName());
	}

	@Test
	void providesTheFactoryByDefault() {
		context.run(c -> {
			assertThat(c).hasSingleBean(IdempotentOperationsFactory.class);
			assertThat(c.getBean(IdempotencyProperties.class))
				.isEqualTo(new IdempotencyProperties(true, Duration.ofSeconds(2)));
		});
	}

	@Test
	void theApplicationsOwnFactoryWins() {
		var own = new IdempotentOperationsFactory(true, Duration.ofSeconds(1), Clock.systemUTC());

		context.withBean("own", IdempotentOperationsFactory.class, () -> own)
			.run(c -> assertThat(c.getBean(IdempotentOperationsFactory.class)).isSameAs(own));
	}

	@Test
	void disabledRefusesABcThatNeedsIt() {
		context.withPropertyValues("liqidator.reliability.idempotency.enabled=false").run(c -> {
			var factory = c.getBean(IdempotentOperationsFactory.class);
			var dataSource = new DriverManagerDataSource("jdbc:none");
			assertThatThrownBy(() -> factory.create("sample", dataSource, new JdbcTransactionManager(dataSource)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("liqidator.reliability.idempotency.enabled");
		});
	}

	@Test
	void aWaitWithoutLimitStopsTheStartup() {
		context.withPropertyValues("liqidator.reliability.idempotency.wait-limit=0s")
			.run(c -> assertThat(c).hasFailed().getFailure().rootCause().hasMessageContaining("waitLimit"));
	}

}
