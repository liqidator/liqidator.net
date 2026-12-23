package net.liqidator.app.core.notifications.infrastructure.messaging;

import io.namastack.outbox.annotation.OutboxHandler;
import net.liqidator.app.core.notifications.api.NotificationsFacade;
import net.liqidator.app.core.notifications.api.SendEmailVerificationCodeV1;

import org.springframework.stereotype.Component;

/**
 * Receives {@link SendEmailVerificationCodeV1}. It has no inbox: a second email after a
 * crash holds the same code and does no harm, and an inbox could not prevent it
 * (TECHNOLOGY-023).
 */
@Component
class EmailVerificationCodeHandler {

	private final NotificationsFacade notifications;

	EmailVerificationCodeHandler(NotificationsFacade notifications) {
		this.notifications = notifications;
	}

	/** The id is stored with every message; it is not changed while any exist. */
	@OutboxHandler(id = "notifications.email-verification-code", processingGroup = "notifications")
	public void handle(SendEmailVerificationCodeV1 command) {
		notifications.sendEmailVerificationCode(command);
	}

}
