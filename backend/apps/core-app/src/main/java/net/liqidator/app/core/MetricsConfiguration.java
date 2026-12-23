package net.liqidator.app.core;

import java.net.URI;
import java.util.Set;

import io.micrometer.registry.otlp.OtlpConfig;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Stops the start if metrics could not be sent safely (TECHNOLOGY-026). Without an
 * address the library itself refuses to start; a missing token would only be a warning
 * every 30 seconds, and plain HTTP would not be noticed at all.
 */
@Configuration(proxyBeanMethods = false)
class MetricsConfiguration {

	private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1");

	/** There is no OtlpConfig where the export is switched off (profile local). */
	@Bean
	SmartInitializingSingleton metricsExportCheck(ObjectProvider<OtlpConfig> config) {
		return () -> config.ifAvailable(MetricsConfiguration::requireSafe);
	}

	static void requireSafe(OtlpConfig config) {
		if (config.headers().values().stream().anyMatch(value -> value.isBlank() || value.startsWith("${"))) {
			throw new IllegalStateException("LIQIDATOR_METRICS_AUTHORIZATION is not set");
		}
		var url = URI.create(config.url());
		if (!"https".equals(url.getScheme()) && !LOCAL_HOSTS.contains(url.getHost())) {
			throw new IllegalStateException("LIQIDATOR_METRICS_URL must use https");
		}
	}

}
