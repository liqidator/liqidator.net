package net.liqidator.app.core;

import java.net.URI;
import java.util.Set;

import io.micrometer.registry.otlp.OtlpConfig;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Stops the start if metrics could not be sent safely (TECHNOLOGY-026). Spring Boot would
 * replace an empty address by one on localhost, only warn about a missing token, and
 * accept plain HTTP.
 */
@Configuration(proxyBeanMethods = false)
class MetricsConfiguration {

	private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1");

	/**
	 * Checks before the first metric is sent. There is no OtlpConfig where the export is
	 * switched off (profile local).
	 */
	@Bean
	static BeanPostProcessor metricsExportCheck(Environment environment) {
		return new BeanPostProcessor() {
			@Override
			public Object postProcessAfterInitialization(Object bean, String beanName) {
				if (bean instanceof OtlpConfig config) {
					// The configured address, because config.url() already has the
					// replacement.
					requireSafe(environment.getProperty("management.otlp.metrics.export.url", ""), config);
				}
				return bean;
			}
		};
	}

	private static void requireSafe(String url, OtlpConfig config) {
		if (url.isBlank()) {
			throw new IllegalStateException("LIQIDATOR_METRICS_URL is not set");
		}
		if (config.headers().values().stream().anyMatch(value -> value.isBlank() || value.startsWith("${"))) {
			throw new IllegalStateException("LIQIDATOR_METRICS_AUTHORIZATION is not set");
		}
		var address = URI.create(url);
		if (!"https".equals(address.getScheme()) && !LOCAL_HOSTS.contains(address.getHost())) {
			throw new IllegalStateException("LIQIDATOR_METRICS_URL must use https");
		}
	}

}
