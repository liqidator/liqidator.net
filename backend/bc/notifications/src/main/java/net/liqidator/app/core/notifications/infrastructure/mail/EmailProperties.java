package net.liqidator.app.core.notifications.infrastructure.mail;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How Notifications sends email (TECHNOLOGY-025), prefix
 * {@code liqidator.notifications.email}. The mail server is configured with
 * {@code spring.mail.*}. Bound and validated once at startup; a change needs a restart.
 *
 * @param from Sender address of every email, for example no-reply@example.com. Required.
 * The mail server must be allowed to send for its domain (SPF and DKIM), otherwise emails
 * are rejected or end up as spam. Not sensitive. Environment variable
 * LIQIDATOR_EMAIL_FROM.
 */
@Validated
@ConfigurationProperties("liqidator.notifications.email")
record EmailProperties(
		@NotBlank @Email(message = "is not an email address; is its environment variable set?") String from) {
}
