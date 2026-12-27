package app.core.notifications.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import app.core.notifications.api.SendEmailVerificationCodeV1;
import app.core.notifications.application.EmailSender.EmailNotSentException;
import app.core.notifications.application.EmailSender.RecipientRejectedException;
import app.shared.messaging.MessageMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class DefaultNotificationsFacadeTest {

	private static final Instant VALID_UNTIL = Instant.parse("2026-12-23T10:15:00Z");

	private final SimpleMeterRegistry metrics = new SimpleMeterRegistry();

	private final List<String> sent = new ArrayList<>();

	@Test
	void theEmailHasTheCodeAndItsEnd() {
		send(VALID_UNTIL.minusMillis(1), (recipient, subject, text) -> sent.add(recipient + subject + text));

		assertThat(sent).singleElement()
			.asString()
			.startsWith("ada@example.com")
			.contains("Your Example verification code", "Your verification code is 012345", "valid until 10:15 UTC");
		assertGivenUp(0, 0);
	}

	@Test
	void anExpiredCodeIsNotSent(CapturedOutput output) {
		send(VALID_UNTIL, (recipient, subject, text) -> sent.add(text));

		assertThat(sent).isEmpty();
		assertGivenUp(1, 0);
		assertThat(output).contains("the code has expired").doesNotContain("ada@example.com", "012345");
	}

	@Test
	void aRejectedAddressIsDoneAndAnyOtherFailureIsRepeated(CapturedOutput output) {
		send(Instant.EPOCH, (recipient, subject, text) -> {
			throw new RecipientRejectedException("rejected");
		});
		assertThat(output).contains("rejected").doesNotContain("ada@example.com", "012345");

		assertThatThrownBy(() -> send(Instant.EPOCH, (recipient, subject, text) -> {
			throw new EmailNotSentException("down");
		})).isInstanceOf(EmailNotSentException.class);
		assertGivenUp(0, 1);
	}

	private void assertGivenUp(int expired, int rejected) {
		var name = "app.notifications.email.given.up";
		assertThat(metrics.get(name).tag("reason", "expired").counter().count()).isEqualTo(expired);
		assertThat(metrics.get(name).tag("reason", "rejected").counter().count()).isEqualTo(rejected);
	}

	private void send(Instant now, EmailSender sender) {
		new DefaultNotificationsFacade(sender, new NotificationsProperties("Example"), Clock.fixed(now, ZoneOffset.UTC),
				metrics)
			.sendEmailVerificationCode(new SendEmailVerificationCodeV1(
					new MessageMetadata(UUID.randomUUID(), UUID.randomUUID(), null, Instant.EPOCH), "ada@example.com",
					"012345", VALID_UNTIL));
	}

}
