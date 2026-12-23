package net.liqidator.app.core.identity.application;

import java.time.Clock;

import net.liqidator.app.core.identity.domain.model.PendingRegistration;
import net.liqidator.app.core.identity.domain.model.VerificationCode;
import net.liqidator.app.core.identity.domain.repository.RegistrationRepository;
import net.liqidator.app.core.notifications.api.SendEmailVerificationCodeV1;
import net.liqidator.app.shared.messaging.MessageMetadata;
import net.liqidator.app.shared.messaging.MessagePublisher;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves a code together with the command to send it: one transaction, so neither exists
 * without the other.
 */
@Component
class VerificationCodes {

	private final RegistrationRepository registrations;

	private final MessagePublisher messages;

	private final Clock clock;

	VerificationCodes(RegistrationRepository registrations, MessagePublisher messages, Clock clock) {
		this.registrations = registrations;
		this.messages = messages;
		this.clock = clock;
	}

	@Transactional(transactionManager = "identityTransactionManager")
	public void sendFirst(PendingRegistration registration, VerificationCode code) {
		registrations.insertPending(registration);
		publish(registration, code);
	}

	@Transactional(transactionManager = "identityTransactionManager")
	public void sendNext(PendingRegistration registration, VerificationCode code) {
		registrations.replaceCode(registration);
		publish(registration, code);
	}

	private void publish(PendingRegistration registration, VerificationCode code) {
		messages.publish(
				new SendEmailVerificationCodeV1(MessageMetadata.start(registration.id(), clock),
						registration.profile().email(), code.value(), registration.sentCode().validUntil()),
				registration.id().toString());
	}

}
