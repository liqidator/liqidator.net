package net.liqidator.app.bff.gateway;

import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * How the BFF calls the core over gRPC (prefix {@code liqidator.bff.core}). Bound and
 * validated once at startup: an invalid value stops the BFF, and a change needs a restart
 * (TECHNOLOGY-021).
 *
 * @param deadline the longest time the BFF waits for one core call before giving up; the
 * browser then gets 504. Optional, default {@code 5s}, also when set empty. A positive
 * duration such as {@code 500ms} or {@code 10s}. May differ per environment, and is not
 * sensitive. Too short a value fails slow but healthy calls; too long a value keeps
 * request threads waiting on a slow core. Environment variable
 * {@code LIQIDATOR_BFF_CORE_DEADLINE}.
 */
@Validated
@ConfigurationProperties("liqidator.bff.core")
public record CoreCallProperties(@DefaultValue("5s") @DurationMin(millis = 1) Duration deadline) {
}
