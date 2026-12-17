package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class UsersDataSourcePropertiesTest {

	private static final String URL = "liqidator.users.datasource.jdbc-url=jdbc:postgresql://db:5432/liqidator";

	private static final String USERNAME = "liqidator.users.datasource.username=users";

	private static final String PASSWORD = "liqidator.users.datasource.password=s3cret";

	private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Binding.class);

	@Test
	void bindsAllThreeValues() {
		runner.withPropertyValues(URL, USERNAME, PASSWORD).run(context -> {
			var properties = context.getBean(UsersDataSourceProperties.class);
			assertThat(properties)
				.isEqualTo(new UsersDataSourceProperties("jdbc:postgresql://db:5432/liqidator", "users", "s3cret"));
			assertThat(properties.toString()).doesNotContain("s3cret");
		});
	}

	@ParameterizedTest
	@ValueSource(strings = { "jdbc-url", "username", "password" })
	void missingValueStopsStartup(String key) {
		runner.withPropertyValues(URL, USERNAME, PASSWORD, "liqidator.users.datasource." + key + "=")
			.run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues(without(key)).run(context -> assertThat(context).hasFailed());
	}

	@Test
	void unsetEnvironmentVariableStopsStartup() {
		runner
			.withPropertyValues(URL, USERNAME,
					"liqidator.users.datasource.password=${LIQIDATOR_USERS_DB_PASSWORD_NOT_SET_IN_TEST}")
			.run(context -> assertThat(context).hasFailed()
				.getFailure()
				.rootCause()
				.hasMessageContaining("its environment variable is missing"));
	}

	@Test
	void furtherHikariSettingsStillBind() {
		var environment = new StandardEnvironment();
		environment.getPropertySources()
			.addFirst(new MapPropertySource("test", Map.of("liqidator.users.datasource.maximum-pool-size", "3")));
		var properties = new UsersDataSourceProperties("jdbc:postgresql://db:5432/liqidator", "users", "s3cret");
		try (var dataSource = new UsersPersistenceConfiguration().usersDataSource(properties, environment)) {
			assertThat(dataSource.getMaximumPoolSize()).isEqualTo(3);
			assertThat(dataSource.getJdbcUrl()).isEqualTo("jdbc:postgresql://db:5432/liqidator");
			assertThat(dataSource.getUsername()).isEqualTo("users");
		}
	}

	private static String[] without(String key) {
		return Stream.of(URL, USERNAME, PASSWORD)
			.filter(value -> !value.startsWith("liqidator.users.datasource." + key + "="))
			.toArray(String[]::new);
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(UsersDataSourceProperties.class)
	static class Binding {

	}

}
