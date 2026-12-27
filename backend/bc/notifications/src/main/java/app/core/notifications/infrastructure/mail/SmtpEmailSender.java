package app.core.notifications.infrastructure.mail;

import java.util.Arrays;
import java.util.stream.Stream;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import app.core.notifications.application.EmailSender;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Sends email by SMTP (TECHNOLOGY-025). */
@Component
@EnableConfigurationProperties(EmailProperties.class)
class SmtpEmailSender implements EmailSender {

	/** SMTP replies from here on are final; 4xx may be tried again (RFC 5321). */
	private static final int PERMANENT_FAILURE = 500;

	private final JavaMailSenderImpl mail;

	private final EmailProperties properties;

	SmtpEmailSender(JavaMailSenderImpl mail, EmailProperties properties) {
		requireSafeSettings(mail);
		this.mail = mail;
		this.properties = properties;
	}

	/** Spring checks none of these: it would fail, or hang, at the first email. */
	private static void requireSafeSettings(JavaMailSenderImpl mail) {
		for (var value : Arrays.asList(mail.getHost(), mail.getUsername(), mail.getPassword())) {
			if (value != null && value.startsWith("${")) {
				throw new IllegalStateException(
						"spring.mail.host, .username or .password is not set: its environment variable is missing");
			}
		}
		if (!StringUtils.hasText(mail.getHost())) {
			throw new IllegalStateException("spring.mail.host is not set");
		}
		for (var timeout : new String[] { "connectiontimeout", "timeout", "writetimeout" }) {
			if (!StringUtils.hasText(mail.getJavaMailProperties().getProperty("mail.smtp." + timeout))) {
				throw new IllegalStateException("spring.mail.properties.mail.smtp." + timeout + " is not set");
			}
		}
	}

	@Override
	public void send(String recipient, String subject, String text) {
		requireBareAddress(recipient);
		var message = new SimpleMailMessage();
		message.setFrom(properties.from());
		message.setTo(recipient);
		message.setSubject(subject);
		message.setText(text);
		try {
			mail.send(message);
		}
		catch (MailException e) {
			// The mail library's exceptions quote the address, so neither their text nor
			// they themselves go further.
			var rejected = causes(e).filter(SMTPAddressFailedException.class::isInstance)
				.map(SMTPAddressFailedException.class::cast)
				.findFirst();
			if (rejected.isPresent() && rejected.get().getReturnCode() >= PERMANENT_FAILURE) {
				throw new RecipientRejectedException(
						"the mail server rejected the address with code " + rejected.get().getReturnCode());
			}
			throw new EmailNotSentException("the mail server did not take the email: "
					+ causes(e).map(cause -> cause.getClass().getSimpleName()).distinct().toList()
					+ rejected.map(r -> ", code " + r.getReturnCode()).orElse(""));
		}
	}

	/**
	 * The mail library also takes "name&lt;address&gt;", comments, lists and groups, and
	 * would send to another address than the one given.
	 */
	private static void requireBareAddress(String recipient) {
		try {
			var parsed = InternetAddress.parse(recipient);
			if (parsed.length == 1 && !parsed[0].isGroup() && recipient.equals(parsed[0].getAddress())) {
				return;
			}
		}
		catch (AddressException e) {
			// Quotes the address, so it goes no further.
		}
		throw new RecipientRejectedException("the address is malformed");
	}

	/** The exception, those Spring collected per message, and what caused them. */
	private static Stream<Throwable> causes(Throwable e) {
		if (e == null) {
			return Stream.empty();
		}
		var more = switch (e) {
			case MailSendException send when send.getMessageExceptions().length > 0 ->
				Stream.of(send.getMessageExceptions());
			case MessagingException messaging -> Stream.of(messaging.getNextException());
			default -> Stream.of(e.getCause());
		};
		return Stream.concat(Stream.of(e), more.flatMap(SmtpEmailSender::causes));
	}

}
