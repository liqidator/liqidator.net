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
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import io.namastack.outbox.OutboxPayloadSerializer;
import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.core.identity.api.Registration;
import net.liqidator.app.core.identity.api.RegistrationRefusedException;
import net.liqidator.app.core.identity.api.RegistrationRefusedException.Reason;
import net.liqidator.app.core.identity.api.RegistrationState;
import net.liqidator.app.core.notifications.api.SendEmailVerificationCodeV1;
import net.liqidator.app.shared.messaging.MessageMetadata;
import net.liqidator.app.shared.messaging.MessagePublisher;
import net.liqidator.app.shared.outbox.PublishingBc;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * BUSINESS/IDENTITY-005 for a login without a verified email: from the entered address
 * over the outbox and a real mail server to the user.
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class EmailVerificationTest extends UsersDatabaseTest {

	private static final String ISSUER = "https://issuer.test/realms/liqidator";

	private static final LocalDate BORN = LocalDate.of(1990, 2, 28);

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	@Autowired
	IdentityFacade identity;

	@Autowired
	OutboxPayloadSerializer serializer;

	@Autowired
	@Qualifier("identityTransactionManager")
	PlatformTransactionManager identityTransactionManager;

	@Autowired
	@Qualifier("identityDataSource")
	DataSource identityDataSource;

	@Autowired
	List<PublishingBc> publishingBcs;

	private final String subject = UUID.randomUUID().toString();

	private final String email = subject + "@example.com";

	private final ExternalLogin login = login(null, false);

	@AfterEach
	void repairTheMailServer() throws Exception {
		recipientsFailWith(451, 0);
	}

	@Test
	void theCodeFromTheEmailCreatesTheUser(CapturedOutput output) throws Exception {
		assertThat(identity.registration(login)).isEqualTo(new Registration(RegistrationState.EMAIL_REQUIRED, null));

		assertThat(identity.submitEmail(login, " " + email + " ")).isEqualTo(RegistrationState.CODE_SENT);

		assertThat(identity.registration(login)).isEqualTo(new Registration(RegistrationState.CODE_SENT, email));
		assertThat(identity.completeLogin(login)).isEqualTo(RegistrationState.CODE_SENT);
		assertThat(userCount()).isZero();
		var code = codes(1).getFirst();
		await(() -> messages() == 0); // the delivered code is not kept

		assertThat(identity.submitCode(login, code)).isEqualTo(RegistrationState.REGISTERED);
		assertThat(identity.submitCode(login, code)).as("repeated").isEqualTo(RegistrationState.REGISTERED);
		assertThat(identity.submitEmail(login, email)).isEqualTo(RegistrationState.REGISTERED);

		assertThat(userCount()).isOne();
		assertThat(admin().sql("SELECT date_of_birth FROM users.app_user WHERE email = ?")
			.param(email)
			.query(LocalDate.class)
			.single()).isEqualTo(BORN);
		assertThat(pendingRows()).isZero();
		assertThat(output).doesNotContain(email, code, BORN.toString());
	}

	@Test
	void aRepeatedRequestSendsNoSecondCode() throws Exception {
		identity.submitEmail(login, email);
		assertThat(identity.submitEmail(login, email)).isEqualTo(RegistrationState.CODE_SENT);

		assertRefused(Reason.RESEND_TOO_SOON, () -> identity.submitEmail(login, "other-" + email));

		await(() -> messages() == 0);
		assertThat(codes(1)).hasSize(1);
	}

	@Test
	void aNewCodeReplacesTheOldOne() throws Exception {
		var wrongAddress = UUID.randomUUID() + "@example.com";
		identity.submitEmail(login, wrongAddress);
		var old = codes(wrongAddress, 1).getFirst();
		aMinuteLater();
		identity.submitEmail(login, email);
		var code = codes(1).getFirst();

		if (!old.equals(code)) { // one in a million
			assertRefused(Reason.CODE_WRONG, () -> identity.submitCode(login, old));
		}
		assertThat(identity.submitCode(login, code)).isEqualTo(RegistrationState.REGISTERED);
		assertThat(userCount()).isOne();
	}

	@Test
	void fiveCodesInTwentyFourHours() throws Exception {
		for (var i = 1; i <= 5; i++) {
			assertThat(identity.submitEmail(login, email)).isEqualTo(RegistrationState.CODE_SENT);
			aMinuteLater();
		}
		assertRefused(Reason.TOO_MANY_CODES, () -> identity.submitEmail(login, email));

		admin().sql(
				"UPDATE identity.pending_registration SET codes_counted_since = now() - interval '24 hours' WHERE subject = ?")
			.param(subject)
			.update();
		assertThat(identity.submitEmail(login, email)).isEqualTo(RegistrationState.CODE_SENT);
		assertThat(codes(6)).hasSize(6);
	}

	@Test
	void parallelGuessesCannotExceedFiveAttempts() throws Exception {
		identity.submitEmail(login, email);
		var code = codes(1).getFirst();
		var wrong = code.equals("000000") ? "000001" : "000000";

		var reasons = inParallel(20, () -> {
			try {
				identity.submitCode(login, wrong);
				return null;
			}
			catch (RegistrationRefusedException e) {
				return e.reason();
			}
		});

		assertThat(reasons).containsOnly(Reason.CODE_WRONG, Reason.TOO_MANY_ATTEMPTS);
		assertThat(Collections.frequency(reasons, Reason.CODE_WRONG)).isEqualTo(5);
		assertRefused(Reason.TOO_MANY_ATTEMPTS, () -> identity.submitCode(login, code));
		assertRefused(Reason.RESEND_TOO_SOON, () -> identity.submitEmail(login, email));
		aMinuteLater();
		identity.submitEmail(login, email);
		var next = codes(2).stream().filter(sent -> !sent.equals(code)).findFirst().orElse(code);
		assertThat(identity.submitCode(login, next)).isEqualTo(RegistrationState.REGISTERED);
	}

	@Test
	void parallelRequestsSendOneCodeAndCreateOneUser() throws Exception {
		assertThat(inParallel(20, () -> identity.submitEmail(login, email))).containsOnly(RegistrationState.CODE_SENT);
		await(() -> messages() == 0);
		var code = codes(1);
		assertThat(code).hasSize(1);

		// Not more than the attempts of one code.
		assertThat(inParallel(5, () -> identity.submitCode(login, code.getFirst())))
			.containsOnly(RegistrationState.REGISTERED);
		assertThat(userCount()).isOne();
	}

	@Test
	void aCodeAndItsMessageAreRolledBackTogether() {
		new TransactionTemplate(identityTransactionManager).executeWithoutResult(status -> {
			identity.submitEmail(login, email);
			assertThat(pendingRowsInThisTransaction()).isOne();
			status.setRollbackOnly();
		});

		assertThat(pendingRows()).isZero();
		assertThat(admin().sql("SELECT count(*) FROM outbox.outbox_record WHERE payload LIKE ?")
			.param("%" + email + "%")
			.query(Long.class)
			.single()).isZero();
	}

	/** Otherwise its first message would fail, long after the start (TECHNOLOGY-023). */
	@Test
	void everyBcThatPublishesIsRegistered() {
		var publishers = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
			.importPackages("net.liqidator.app.core")
			.stream()
			.filter(type -> type.getDirectDependenciesFromSelf()
				.stream()
				.anyMatch(dependency -> dependency.getTargetClass().isEquivalentTo(MessagePublisher.class)))
			.map(type -> type.getPackageName().split("[.]")[4])
			.collect(Collectors.toSet());

		assertThat(publishingBcs).extracting(PublishingBc::name).containsExactlyInAnyOrderElementsOf(publishers);
	}

	@Test
	void anExpiredCodeIsRefused() throws Exception {
		identity.submitEmail(login, email);
		var code = codes(1).getFirst();
		admin().sql("UPDATE identity.pending_registration SET code_valid_until = now() WHERE subject = ?")
			.param(subject)
			.update();

		assertRefused(Reason.CODE_EXPIRED, () -> identity.submitCode(login, code));
		assertThat(userCount()).isZero();
	}

	@Test
	void aLaterLoginWithAVerifiedEmailNeedsNoCode() {
		identity.submitEmail(login, "typed-" + email);
		var verified = login(email, true);

		assertThat(identity.registration(verified).state()).isEqualTo(RegistrationState.COMPLETING);
		assertThat(identity.completeLogin(verified)).isEqualTo(RegistrationState.REGISTERED);

		assertThat(userCount()).isOne();
	}

	@Test
	void noCodeIsSentForAVerifiedLogin() {
		assertThat(identity.submitEmail(login(email, true), "typed-" + email)).isEqualTo(RegistrationState.REGISTERED);

		assertThat(userCount()).isOne();
	}

	@Test
	void invalidInputIsNotCounted() {
		for (var invalid : new String[] { null, " ", "no-address", "a b@example.com", "x".repeat(250) + "@example.com",
				"ceo.company.com<me@evil.com>", "me@evil.com(ceo)", "me@evil.com,", "<me@evil.com>", "g:me@evil.com;",
				"\"a\"@evil.com" }) {
			assertThatThrownBy(() -> identity.submitEmail(login, invalid)).isInstanceOf(IllegalArgumentException.class);
		}
		assertThat(pendingRows()).isZero();

		assertThat(identity.submitCode(login, "123456")).as("no code was sent")
			.isEqualTo(RegistrationState.EMAIL_REQUIRED);
		identity.submitEmail(login, email);
		assertThatThrownBy(() -> identity.submitCode(login, "12345")).isInstanceOf(IllegalArgumentException.class);
		assertThat(admin().sql("SELECT code_attempts FROM identity.pending_registration WHERE subject = ?")
			.param(subject)
			.query(Integer.class)
			.single()).isZero();
	}

	@Test
	void theEmailArrivesOnceTheMailServerWorksAgain(CapturedOutput output) throws Exception {
		recipientsFailWith(451, 100);

		assertThat(identity.submitEmail(login, email)).isEqualTo(RegistrationState.CODE_SENT);

		await(() -> admin().sql("SELECT count(*) FROM outbox.outbox_record WHERE failure_reason LIKE '%code 451%'")
			.query(Long.class)
			.single() > 0);
		assertThat(admin().sql("SELECT string_agg(failure_reason, ' ') FROM outbox.outbox_record")
			.query(String.class)
			.single()).doesNotContain(email);
		recipientsFailWith(451, 0);

		assertThat(identity.submitCode(login, codes(1).getFirst())).isEqualTo(RegistrationState.REGISTERED);
		assertThat(output).doesNotContain(email);
	}

	@Test
	void aRejectedAddressDoesNotHoldBackTheCorrectedOne(CapturedOutput output) throws Exception {
		recipientsFailWith(550, 100);
		identity.submitEmail(login, "typo-" + email);
		await(() -> messages() == 0);
		assertThat(output).contains("rejected the address with code 550").doesNotContain(email);

		recipientsFailWith(550, 0);
		aMinuteLater();
		identity.submitEmail(login, email);

		assertThat(identity.submitCode(login, codes(1).getFirst())).isEqualTo(RegistrationState.REGISTERED);
	}

	/** Undelivered messages outlive a deployment, so their JSON must stay readable. */
	@Test
	void theStoredFormOfTheCommandDoesNotChange() throws Exception {
		var command = new SendEmailVerificationCodeV1(
				new MessageMetadata(UUID.fromString("0b0f2f4e-3c5e-4c0a-9a55-6f1c2d3e4f50"),
						UUID.fromString("7d9b1f5a-2a4b-4f63-8f0e-1a2b3c4d5e6f"), null,
						Instant.parse("2026-12-23T10:00:00Z")),
				"ada@example.com", "012345", Instant.parse("2026-12-23T10:15:00Z"));
		var sample = new ClassPathResource("messages/SendEmailVerificationCodeV1.json")
			.getContentAsString(StandardCharsets.UTF_8);
		var json = JsonMapper.builder().build();

		assertThat(json.readTree(serializer.serialize(command))).isEqualTo(json.readTree(sample));
		assertThat(serializer.deserialize(sample, SendEmailVerificationCodeV1.class)).isEqualTo(command);
		assertThat(command).asString().doesNotContain("ada@example.com", "012345");
	}

	@Test
	void theDeployedSettingsNeverSendUnencrypted() throws IOException {
		var properties = new Properties();
		for (var source : new YamlPropertySourceLoader().load("core", new ClassPathResource("application.yml"))) {
			for (var name : ((EnumerablePropertySource<?>) source).getPropertyNames()) {
				if (name.startsWith("spring.mail.properties.")) {
					properties.setProperty(name.substring("spring.mail.properties.".length()),
							String.valueOf(source.getProperty(name)));
				}
			}
		}
		var sender = new JavaMailSenderImpl();
		sender.setJavaMailProperties(properties);
		sender.setUsername("user");
		sender.setPassword("password");
		sender.setHost(MAILPIT.getHost());
		sender.setPort(MAILPIT.getMappedPort(1025));
		var message = new SimpleMailMessage();
		message.setFrom("no-reply@example.com");
		message.setTo(email);

		assertThatThrownBy(() -> sender.send(message)).isInstanceOf(MailException.class)
			.hasStackTraceContaining("STARTTLS is required");
	}

	private ExternalLogin login(String tokenEmail, boolean verified) {
		return new ExternalLogin(ISSUER, subject, tokenEmail, verified, "Ada", "Lovelace", BORN);
	}

	private static void assertRefused(Reason reason, Runnable call) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(RegistrationRefusedException.class,
				e -> assertThat(e.reason()).isEqualTo(reason));
	}

	private void aMinuteLater() {
		admin().sql(
				"UPDATE identity.pending_registration SET code_sent_at = code_sent_at - interval '60 seconds' WHERE subject = ?")
			.param(subject)
			.update();
	}

	private static <T> List<T> inParallel(int times, Callable<T> call) throws InterruptedException, ExecutionException {
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var results = new java.util.ArrayList<T>();
			for (var result : executor.invokeAll(Collections.nCopies(times, call))) {
				results.add(result.get());
			}
			return results;
		}
	}

	private List<String> codes(int expected) throws Exception {
		return codes(email, expected);
	}

	/** The codes in the emails to this address, once that many have arrived. */
	private static List<String> codes(String address, int expected) throws Exception {
		var search = "/api/v1/search?query=" + URLEncoder.encode("to:\"" + address + "\"", StandardCharsets.UTF_8);
		await(() -> matches("\"ID\":\"([^\"]+)\"", http("GET", search, null)).size() >= expected);
		return matches("\"ID\":\"([^\"]+)\"", http("GET", search, null)).stream()
			.flatMap(
					id -> matches("code is ([0-9]{6})", http("GET", "/api/v1/message/" + id, null)).stream().distinct())
			.toList();
	}

	private static void recipientsFailWith(int code, int probability) {
		http("PUT", "/api/v1/chaos",
				"{\"Recipient\":{\"ErrorCode\":%d,\"Probability\":%d}}".formatted(code, probability));
	}

	private static List<String> matches(String pattern, String text) {
		return Pattern.compile(pattern).matcher(text).results().map(match -> match.group(1)).toList();
	}

	private static String http(String method, String path, String body) {
		try {
			var response = HTTP.send(HttpRequest
				.newBuilder(URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path))
				.method(method,
						body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
				.build(), HttpResponse.BodyHandlers.ofString());
			assertThat(response.statusCode()).isEqualTo(200);
			return response.body();
		}
		catch (IOException | InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	private long messages() {
		return admin().sql("""
				SELECT count(*) FROM outbox.outbox_record WHERE record_key LIKE
				'%' || (SELECT id FROM identity.pending_registration WHERE subject = ?)""")
			.param(subject)
			.query(Long.class)
			.single();
	}

	private long pendingRows() {
		return admin().sql("SELECT count(*) FROM identity.pending_registration WHERE subject = ?")
			.param(subject)
			.query(Long.class)
			.single();
	}

	private long pendingRowsInThisTransaction() {
		return JdbcClient.create(identityDataSource)
			.sql("SELECT count(*) FROM identity.pending_registration WHERE subject = ?")
			.param(subject)
			.query(Long.class)
			.single();
	}

	private long userCount() {
		return admin().sql("SELECT count(*) FROM users.app_user WHERE email = ?")
			.param(email)
			.query(Long.class)
			.single();
	}

	private static void await(BooleanSupplier condition) throws InterruptedException {
		var end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
		while (!condition.getAsBoolean()) {
			assertThat(System.nanoTime()).as("still waiting").isLessThan(end);
			Thread.sleep(50);
		}
	}

}
