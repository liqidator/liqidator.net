package net.liqidator.app.core;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.core.notifications.api.NotificationsFacade;
import net.liqidator.app.core.notifications.api.SendEmailVerificationCodeV1;
import net.liqidator.app.shared.messaging.MessageMetadata;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TECHNOLOGY-026: the core's metrics reach a real Prometheus under the names the alert
 * rules use, and nothing else does. The rules' thresholds and timing are tested by the
 * Gradle task verifyAlertRules.
 */
@ExtendWith(OutputCaptureExtension.class)
class MetricsTest {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private static final String DATABASE = "metrics";

	// v3.17.0, the same image as verifyAlertRules
	private static final GenericContainer<?> PROMETHEUS = new GenericContainer<>(
			"prom/prometheus@sha256:a6f2ddb4d32d78318cb4b13444db5bc15121785be19b74599ae1067a9a20761c")
		.withCommand("--config.file=/etc/prometheus/prometheus.yml", "--web.enable-otlp-receiver")
		.withCopyToContainer(Transferable.of("""
				global:
				  evaluation_interval: 1s
				rule_files: [/etc/prometheus/outbox-alerts.yml]
				"""), "/etc/prometheus/prometheus.yml")
		.withCopyFileToContainer(MountableFile.forHostPath("../../../infra/monitoring/outbox-alerts.yml", 0644),
				"/etc/prometheus/outbox-alerts.yml")
		.withExposedPorts(9090)
		.waitingFor(Wait.forHttp("/-/ready").forPort(9090));

	/**
	 * A database of its own: the cores of the other tests would deliver, and count, the
	 * messages of a shared one.
	 */
	@BeforeAll
	static void createDatabase() throws IOException {
		UsersDatabaseTest.admin().sql("CREATE DATABASE " + DATABASE).update();
		var provision = new ClassPathResource("db/provision.sql").getContentAsString(StandardCharsets.UTF_8);
		admin().sql(provision.replaceAll("CREATE ROLE .*;", "")).update(); // roles exist
	}

	@Test
	void everyAlertSeesItsProblemAndNothingElseIsSent() throws Exception {
		PROMETHEUS.start();
		var email = UUID.randomUUID() + "@example.com";
		var login = new ExternalLogin("https://issuer.test/realms/liqidator", UUID.randomUUID().toString(), null, false,
				"Ada", "Lovelace", null);
		try (var core = start(
				"http://" + PROMETHEUS.getHost() + ":" + PROMETHEUS.getMappedPort(9090) + "/api/v1/otlp/v1/metrics")) {
			assertThat(ClassUtils.isPresent("org.springframework.boot.web.server.context.WebServerApplicationContext",
					null))
				.as("the core has no web server that could offer metrics")
				.isFalse();
			await(() -> query("liqidator_notifications_email_given_up_total").size() == 2);
			await(() -> query("outbox_metrics_collection_last_success_timestamp_seconds > 0").size() == 1);
			await(() -> alerts().isEmpty());

			var notifications = core.getBean(NotificationsFacade.class);
			notifications.sendEmailVerificationCode(command(email, Instant.EPOCH));
			recipientsFailWith(550, 100);
			for (var i = 0; i < 5; i++) {
				notifications.sendEmailVerificationCode(command(email, Instant.now().plusSeconds(900)));
			}
			// One message fails for good, and a second one of the same person waits.
			recipientsFailWith(451, 100);
			var identity = core.getBean(IdentityFacade.class);
			identity.submitEmail(login, email);
			await(() -> count("status = 'FAILED'") == 1);
			admin().sql("UPDATE identity.pending_registration SET code_sent_at = code_sent_at - interval '1 minute'")
				.update();
			identity.submitEmail(login, email);
			// Both, because their order decides which one waits.
			admin().sql("UPDATE outbox.outbox_record SET created_at = created_at - interval '6 minutes'").update();

			await(() -> alerts().equals(Map.of("OutboxMessageFailed", "pending", "OutboxDeliveryDelayed", "pending",
					"EmailsExpired", "firing", "EmailsRejected", "firing")));
			assertThat(sent()).isEqualTo(Map.of( //
					"outbox_records", "instance, job, outbox_channel, outbox_record_status", //
					"outbox_instance_records_oldest_age_seconds", "instance, job, outbox_channel", //
					"outbox_metrics_collection_last_success_timestamp_seconds", "instance, job, outbox_channel", //
					"liqidator_notifications_email_given_up_total", "instance, job, reason", //
					"target_info", "instance, job, telemetry_sdk_language, telemetry_sdk_name, telemetry_sdk_version"));
			assertThat(get("/api/v1/series?match[]=" + encode("{__name__=~\".+\"}")).toString()).doesNotContain(email,
					login.subject());
		}
		finally {
			recipientsFailWith(451, 0);
			PROMETHEUS.stop();
		}
	}

	@Test
	void anUnreachableMetricsServerDoesNotStopDelivery(CapturedOutput output) throws Exception {
		var email = UUID.randomUUID() + "@example.com";
		try (var core = start("http://localhost:1/v1/metrics")) {
			await(() -> output.toString().contains("Failed to publish metrics"));
			core.getBean(IdentityFacade.class)
				.submitEmail(new ExternalLogin("https://issuer.test/realms/liqidator", UUID.randomUUID().toString(),
						null, false, "Ada", "Lovelace", null), email);
			await(() -> http(UsersDatabaseTest.MAILPIT, 8025, "GET",
					"/api/v1/search?query=" + encode("to:\"" + email + "\""), "")
				.contains(email));
		}
		assertThat(output).doesNotContain("secret-token");
	}

	/** Set but empty is what a blank secret or a compose file without a value gives. */
	@Test
	void theCoreStartsOnlyIfMetricsCanBeSentSafely() {
		assertThatThrownBy(() -> start(null)).hasStackTraceContaining("LIQIDATOR_METRICS_URL");
		assertThatThrownBy(() -> start("")).hasStackTraceContaining("LIQIDATOR_METRICS_URL is not set");
		assertThatThrownBy(() -> start("http://metrics.example/v1/metrics"))
			.hasStackTraceContaining("LIQIDATOR_METRICS_URL must use https");
		for (var token : new String[] { null, "" }) {
			assertThatThrownBy(() -> start("https://metrics.example/v1/metrics", token))
				.hasStackTraceContaining("LIQIDATOR_METRICS_AUTHORIZATION is not set");
		}
	}

	private static ConfigurableApplicationContext start(String url) {
		return start(url, "Bearer secret-token");
	}

	private static ConfigurableApplicationContext start(String url, String authorization) {
		var settings = new HashMap<>(UsersDatabaseTest.settings());
		settings.replaceAll((name, value) -> name.endsWith("jdbc-url") ? jdbcUrl() : value);
		settings.put("management.otlp.metrics.export.enabled", "true");
		if (url != null) {
			settings.put("management.otlp.metrics.export.url", url);
		}
		if (authorization != null) {
			settings.put("management.otlp.metrics.export.headers.Authorization", authorization);
		}
		settings.put("management.otlp.metrics.export.step", "1s");
		settings.put("namastack.outbox.observability.metrics.refresh-interval", "500ms");
		settings.put("namastack.outbox.retry.max-retries", "1");
		return new SpringApplicationBuilder(CoreApplication.class).run(settings.entrySet()
			.stream()
			.map(setting -> "--" + setting.getKey() + "=" + setting.getValue())
			.toArray(String[]::new));
	}

	private static SendEmailVerificationCodeV1 command(String email, Instant validUntil) {
		return new SendEmailVerificationCodeV1(
				new MessageMetadata(UUID.randomUUID(), UUID.randomUUID(), null, Instant.EPOCH), email, "012345",
				validUntil);
	}

	/** Name and state of every alert that is not inactive. */
	private static Map<String, String> alerts() {
		var alerts = new HashMap<String, String>();
		get("/api/v1/alerts").path("data")
			.path("alerts")
			.forEach(alert -> alerts.put(alert.path("labels").path("alertname").asString(),
					alert.path("state").asString()));
		return alerts;
	}

	/** Every metric except Prometheus' own, with the names of its labels. */
	private static Map<String, String> sent() {
		var sent = new TreeMap<String, String>();
		get("/api/v1/series?match[]=" + encode("{__name__!~\"ALERTS.*\",__name__!=\"\"}")).path("data")
			.forEach(series -> {
				var labels = new TreeSet<>(series.propertyNames());
				labels.remove("__name__");
				sent.merge(series.path("__name__").asString(), String.join(", ", labels),
						(known, more) -> known.equals(more) ? known : known + " or " + more);
			});
		return sent;
	}

	private static JsonNode query(String expression) {
		return get("/api/v1/query?query=" + encode(expression)).path("data").path("result");
	}

	private static JsonNode get(String path) {
		return JsonMapper.shared().readTree(http(PROMETHEUS, 9090, "GET", path, ""));
	}

	private static String encode(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8);
	}

	private static void recipientsFailWith(int code, int probability) {
		http(UsersDatabaseTest.MAILPIT, 8025, "PUT", "/api/v1/chaos",
				"{\"Recipient\":{\"ErrorCode\":%d,\"Probability\":%d}}".formatted(code, probability));
	}

	private static String http(GenericContainer<?> server, int port, String method, String path, String body) {
		try {
			var url = URI
				.create("http://" + server.getHost() + ":" + server.getMappedPort(port) + path.replace("[]", "%5B%5D"));
			var response = HTTP.send(
					HttpRequest.newBuilder(url).method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
					HttpResponse.BodyHandlers.ofString());
			assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
			return response.body();
		}
		catch (IOException | InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	private static long count(String condition) {
		return admin().sql("SELECT count(*) FROM outbox.outbox_record WHERE " + condition).query(Long.class).single();
	}

	private static String jdbcUrl() {
		return UsersDatabaseTest.POSTGRES.getJdbcUrl()
			.replace("/" + UsersDatabaseTest.POSTGRES.getDatabaseName(), "/" + DATABASE);
	}

	private static JdbcClient admin() {
		return JdbcClient.create(new DriverManagerDataSource(jdbcUrl(), UsersDatabaseTest.POSTGRES.getUsername(),
				UsersDatabaseTest.POSTGRES.getPassword()));
	}

	private static void await(BooleanSupplier condition) throws InterruptedException {
		var end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
		while (!condition.getAsBoolean()) {
			assertThat(System.nanoTime()).as("still waiting").isLessThan(end);
			Thread.sleep(100);
		}
	}

}
