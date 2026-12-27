package app.core.notifications.application;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import app.core.notifications.api.NotificationsFacade;
import app.core.notifications.api.SendEmailVerificationCodeV1;
import app.core.notifications.application.EmailSender.RecipientRejectedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

@Service
@EnableConfigurationProperties(NotificationsProperties.class)
class DefaultNotificationsFacade implements NotificationsFacade {

	private static final Logger LOG = LoggerFactory.getLogger(DefaultNotificationsFacade.class);

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm 'UTC'").withZone(ZoneOffset.UTC);

	private final EmailSender emails;

	private final NotificationsProperties properties;

	private final Clock clock;

	private final Counter expired;

	private final Counter rejected;

	DefaultNotificationsFacade(EmailSender emails, NotificationsProperties properties, Clock clock,
			MeterRegistry metrics) {
		this.emails = emails;
		this.properties = properties;
		this.clock = clock;
		this.expired = givenUp(metrics, "expired");
		this.rejected = givenUp(metrics, "rejected");
	}

	/**
	 * Created at the start, so that the metrics server sees 0 instead of nothing. The
	 * alerts in infra/monitoring use the name and the reasons (TECHNOLOGY-026).
	 */
	private static Counter givenUp(MeterRegistry metrics, String reason) {
		return Counter.builder("app.notifications.email.given.up")
			.description("Emails that were not sent and will not be tried again")
			.tag("reason", reason)
			.register(metrics);
	}

	@Override
	public String name() {
		return "notifications";
	}

	@Override
	public void sendEmailVerificationCode(SendEmailVerificationCodeV1 command) {
		var metadata = command.metadata();
		if (!clock.instant().isBefore(command.validUntil())) {
			// Not a failure: a failed message would hold back this person's next code.
			expired.increment();
			LOG.warn("Verification email not sent, the code has expired (message {}, process {})", metadata.messageId(),
					metadata.correlationId());
			return;
		}
		try {
			emails.send(command.recipient(), "Your %s verification code".formatted(properties.productName()), """
					Your verification code is %s

					Enter it on the registration page. It is valid until %s.

					If you did not ask for this code, you can ignore this email.
					""".formatted(command.code(), TIME.format(command.validUntil())));
		}
		catch (RecipientRejectedException e) {
			rejected.increment();
			LOG.warn("Verification email not sent, {} (message {}, process {})", e.getMessage(), metadata.messageId(),
					metadata.correlationId());
		}
	}

}
