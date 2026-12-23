package net.liqidator.app.core.notifications.application;

/** Port to the mail server (TECHNOLOGY-025). */
public interface EmailSender {

	/**
	 * Hands a plain-text email to the mail server. Accepted there does not mean
	 * delivered.
	 * @throws RecipientRejectedException if the server refuses the address for good
	 * @throws EmailNotSentException for any other failure
	 */
	void send(String recipient, String subject, String text);

	/** The mail server refuses the address for good; sending again is pointless. */
	class RecipientRejectedException extends RuntimeException {

		public RecipientRejectedException(String reason) {
			super(reason);
		}

	}

	/**
	 * The email was not sent and may be sent again. The outbox stores the message of this
	 * exception, so it must not contain the address or the text.
	 */
	class EmailNotSentException extends RuntimeException {

		public EmailNotSentException(String reason) {
			super(reason);
		}

	}

}
