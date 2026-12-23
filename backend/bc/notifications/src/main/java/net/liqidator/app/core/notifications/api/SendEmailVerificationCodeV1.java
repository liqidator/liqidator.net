package net.liqidator.app.core.notifications.api;

import java.time.Instant;

import net.liqidator.app.shared.messaging.Message;
import net.liqidator.app.shared.messaging.MessageMetadata;

/**
 * Command: send a person the code that proves an email address is theirs
 * (BUSINESS/IDENTITY-005). Publish it in the transaction that saves the code. It is sent
 * at least once, so the same email may arrive twice. It is not sent at all after
 * {@code validUntil} or to an address the mail server rejects; the publisher is not told.
 *
 * @param recipient a validated email address
 * @param code the secret, as the person will type it
 * @param validUntil when the code stops working
 */
public record SendEmailVerificationCodeV1(MessageMetadata metadata, String recipient, String code,
		Instant validUntil) implements Message {

	/** Without the address and the code. */
	@Override
	public String toString() {
		return "SendEmailVerificationCodeV1[" + metadata + "]";
	}

}
