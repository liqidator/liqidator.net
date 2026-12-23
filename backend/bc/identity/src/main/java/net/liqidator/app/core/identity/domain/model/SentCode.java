package net.liqidator.app.core.identity.domain.model;

import java.time.Duration;
import java.time.Instant;

/**
 * The last code sent for a registration, and how many before it (BUSINESS/IDENTITY-005).
 *
 * @param attempts how often a code was checked against it
 * @param codesSent codes since {@code countedSince}, including this one
 */
public record SentCode(String hash, Instant validUntil, int attempts, int codesSent, Instant countedSince,
		Instant sentAt) {

	public static final int MAX_ATTEMPTS = 5;

	private static final Duration VALIDITY = Duration.ofMinutes(15);

	private static final Duration WAIT_BEFORE_NEXT = Duration.ofSeconds(60);

	private static final int MAX_CODES = 5;

	private static final Duration MAX_CODES_WITHIN = Duration.ofHours(24);

	static SentCode first(String hash, Instant now) {
		return new SentCode(hash, now.plus(VALIDITY), 0, 1, now, now);
	}

	SentCode next(String hash, Instant now) {
		return countingRestarts(now) ? first(hash, now)
				: new SentCode(hash, now.plus(VALIDITY), 0, codesSent + 1, countedSince, now);
	}

	public boolean expired(Instant now) {
		return !now.isBefore(validUntil);
	}

	public boolean usedUp() {
		return attempts >= MAX_ATTEMPTS;
	}

	public boolean tooSoonForNext(Instant now) {
		return now.isBefore(sentAt.plus(WAIT_BEFORE_NEXT));
	}

	public boolean limitReached(Instant now) {
		return codesSent >= MAX_CODES && !countingRestarts(now);
	}

	private boolean countingRestarts(Instant now) {
		return !now.isBefore(countedSince.plus(MAX_CODES_WITHIN));
	}

}
