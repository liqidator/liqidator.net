package net.liqidator.app.core.notifications.infrastructure.mail;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import net.liqidator.app.core.notifications.application.EmailSender.EmailNotSentException;
import net.liqidator.app.core.notifications.application.EmailSender.RecipientRejectedException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With a real SMTP server; every failure must hide the address. */
class SmtpEmailSenderTest {

	private static final String ADDRESS = "ada@example.com";

	// v1.35.1
	private static final GenericContainer<?> MAILPIT = new GenericContainer<>(
			"axllent/mailpit@sha256:1f1a10999bb1ff72519f4d2693b1e08d878dd90f3beeb6abb5ecf1889f960721")
		.withEnv("MP_ENABLE_CHAOS", "true")
		.withExposedPorts(1025, 8025)
		.waitingFor(Wait.forListeningPorts(1025, 8025));

	@BeforeAll
	static void start() {
		MAILPIT.start();
	}

	@AfterAll
	static void stop() {
		MAILPIT.stop();
	}

	@Test
	void sendsPlainText() throws Exception {
		sender(MAILPIT.getMappedPort(1025)).send("text@example.com", "Subject", "Žluťoučký text 012345");

		assertThat(http("GET", "/api/v1/message/latest", null)).contains("\"Subject\":\"Subject\"", "text@example.com",
				"no-reply@example.com", "Žluťoučký text 012345");
	}

	@Test
	void tellsAPermanentRejectionFromATemporaryOne() throws Exception {
		var sender = sender(MAILPIT.getMappedPort(1025));
		try {
			failing("Recipient", 550);
			assertThatThrownBy(() -> sender.send(ADDRESS, "s", "t")).isInstanceOf(RecipientRejectedException.class)
				.hasNoCause()
				.hasMessage("the mail server rejected the address with code 550");

			failing("Recipient", 451);
			assertThatThrownBy(() -> sender.send(ADDRESS, "s", "t")).isInstanceOf(EmailNotSentException.class)
				.hasNoCause()
				.hasMessageContaining("code 451")
				.hasMessageNotContaining(ADDRESS);

			// Our own sender address is refused: a wrong setup, not a wrong recipient.
			failing("Sender", 550);
			assertThatThrownBy(() -> sender.send(ADDRESS, "s", "t")).isInstanceOf(EmailNotSentException.class)
				.hasNoCause()
				.hasMessageNotContaining(ADDRESS);
		}
		finally {
			http("PUT", "/api/v1/chaos", "{}");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "a,b@example.com", "a@b@example.com", "<x@example.com", "ceo.company.com<me@example.com>",
			"me@example.com(ceo)", "me@example.com,", "<me@example.com>", "g:me@example.com;" })
	void aMalformedAddressIsNotTriedAgain(String address) {
		assertThatThrownBy(() -> sender(MAILPIT.getMappedPort(1025)).send(address, "s", "t"))
			.isInstanceOf(RecipientRejectedException.class)
			.hasNoCause()
			.hasMessageNotContaining(address);
	}

	@Test
	void doesNotWaitForeverForASilentServer() throws Exception {
		try (var silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			var start = System.nanoTime();

			assertThatThrownBy(() -> sender(silent.getLocalPort()).send(ADDRESS, "s", "t"))
				.isInstanceOf(EmailNotSentException.class)
				.hasNoCause();

			assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
		}
	}

	@Test
	void unsafeSettingsStopTheStartup() {
		var withoutTimeout = mail(25);
		withoutTimeout.getJavaMailProperties().remove("mail.smtp.timeout");
		var unset = mail(25);
		unset.setPassword("${LIQIDATOR_SMTP_PASSWORD}");
		var withoutHost = mail(25);
		withoutHost.setHost("");

		for (var mail : new JavaMailSenderImpl[] { withoutTimeout, unset, withoutHost }) {
			assertThatIllegalStateException()
				.isThrownBy(() -> new SmtpEmailSender(mail, new EmailProperties("a@b.test")))
				.withMessageContaining("is not set");
		}
	}

	private static SmtpEmailSender sender(int port) {
		return new SmtpEmailSender(mail(port), new EmailProperties("no-reply@example.com"));
	}

	private static JavaMailSenderImpl mail(int port) {
		var mail = new JavaMailSenderImpl();
		mail.setHost("localhost");
		mail.setPort(port);
		mail.setDefaultEncoding("UTF-8");
		for (var timeout : new String[] { "connectiontimeout", "timeout", "writetimeout" }) {
			mail.getJavaMailProperties().setProperty("mail.smtp." + timeout, "1000");
		}
		return mail;
	}

	private static void failing(String step, int code) throws Exception {
		http("PUT", "/api/v1/chaos", "{\"%s\":{\"ErrorCode\":%d,\"Probability\":100}}".formatted(step, code));
	}

	private static String http(String method, String path, String body) throws Exception {
		try (var client = HttpClient.newHttpClient()) {
			var response = client.send(HttpRequest
				.newBuilder(URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path))
				.method(method,
						body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
				.build(), HttpResponse.BodyHandlers.ofString());
			assertThat(response.statusCode()).isEqualTo(200);
			return response.body();
		}
	}

}
