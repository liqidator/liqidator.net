package app.core.notifications.application;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * What the texts of Notifications say (TECHNOLOGY-021), prefix {@code app.notifications}.
 * Bound and validated once at startup; a change needs a restart.
 *
 * @param productName Name of the product in the subject of emails. Required. Set in the
 * core's application.yml from product.name, whose only source is productName in
 * backend/gradle.properties. The same in every environment. Not sensitive.
 */
@Validated
@ConfigurationProperties("app.notifications")
record NotificationsProperties(@NotBlank String productName) {
}
