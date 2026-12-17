package net.liqidator.app.bff;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import net.liqidator.app.bff.gateway.CoreCallProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class CoreCallPropertiesTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Binding.class);

	@Test
	void deadlineDefaultsToFiveSeconds() {
		runner.run(context -> assertThat(context.getBean(CoreCallProperties.class).deadline())
			.isEqualTo(Duration.ofSeconds(5)));
	}

	@Test
	void emptyDeadlineMeansTheDefault() {
		runner.withPropertyValues("liqidator.bff.core.deadline=")
			.run(context -> assertThat(context.getBean(CoreCallProperties.class).deadline())
				.isEqualTo(Duration.ofSeconds(5)));
	}

	@Test
	void deadlineBindsADuration() {
		runner.withPropertyValues("liqidator.bff.core.deadline=500ms")
			.run(context -> assertThat(context.getBean(CoreCallProperties.class).deadline())
				.isEqualTo(Duration.ofMillis(500)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "0s", "-1s" })
	void invalidDeadlineStopsStartup(String value) {
		runner.withPropertyValues("liqidator.bff.core.deadline=" + value)
			.run(context -> assertThat(context).hasFailed());
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(CoreCallProperties.class)
	static class Binding {

	}

}
