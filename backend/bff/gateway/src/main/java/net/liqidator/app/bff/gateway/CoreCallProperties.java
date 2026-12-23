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
 * <p>
 * The {@code @param} texts become the descriptions in the generated configuration
 * metadata, so they are plain sentences without Javadoc tags.
 *
 * @param deadline Longest time the BFF waits for one core call before giving up; the
 * browser then gets 504. Optional, default 5s, also when set empty. A positive duration
 * such as 500ms or 10s. May differ per environment, and is not sensitive. Too short a
 * value fails slow but healthy calls; too long a value keeps request threads waiting on a
 * slow core. Must be longer than the core's liqidator.reliability.idempotency.wait-limit
 * (default 2s), otherwise a repeated request gets 504 instead of requestInProgress; this
 * is not checked. Environment variable LIQIDATOR_BFF_CORE_DEADLINE.
 */
@Validated
@ConfigurationProperties("liqidator.bff.core")
public record CoreCallProperties(@DefaultValue("5s") @DurationMin(millis = 1) Duration deadline) {
}
