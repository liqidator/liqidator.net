package net.liqidator.app.shared.idempotency.autoconfigure;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Idempotency keys (ARCHITECTURE-016), prefix {@code liqidator.reliability.idempotency}.
 * Bound and validated once at startup; a change needs a restart.
 *
 * @param enabled Whether BCs may use idempotency keys. Default true. If false while a BC
 * has idempotent operations, the application does not start; it never runs without the
 * protection. Not sensitive.
 * @param waitLimit How long a repeated request waits for the first one with the same key
 * before it is answered with requestInProgress. Default 2s, at least 1ms. Must be shorter
 * than the caller's deadline (liqidator.bff.core.deadline in the BFF, default 5s),
 * otherwise the caller gives up first; this is not checked. A higher value keeps a
 * database connection busy for longer. Not sensitive.
 */
@Validated
@ConfigurationProperties("liqidator.reliability.idempotency")
record IdempotencyProperties(@DefaultValue("true") boolean enabled,
		// PostgreSQL reads a lock_timeout of 0 as "wait forever".
		@DefaultValue("2s") @DurationMin(millis = 1) Duration waitLimit) {
}
