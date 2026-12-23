package net.liqidator.app.core.identity.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** The limits of BUSINESS/IDENTITY-005 at their exact edges. */
class SentCodeTest {

	private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");

	private final SentCode first = SentCode.first("hash", START);

	@Test
	void aCodeIsValidForFifteenMinutes() {
		assertThat(first.expired(START.plus(Duration.ofMinutes(15)).minusMillis(1))).isFalse();
		assertThat(first.expired(START.plus(Duration.ofMinutes(15)))).isTrue();
	}

	@Test
	void theNextCodeWaitsForAMinute() {
		assertThat(first.tooSoonForNext(START.plusMillis(59_999))).isTrue();
		assertThat(first.tooSoonForNext(START.plusSeconds(60))).isFalse();
	}

	@Test
	void fiveCodesInTwentyFourHours() {
		var code = first;
		for (var i = 1; i < 5; i++) {
			assertThat(code.limitReached(START.plus(Duration.ofHours(i)))).isFalse();
			code = code.next("hash", START.plus(Duration.ofHours(i)));
		}
		assertThat(code.codesSent()).isEqualTo(5);
		assertThat(code.limitReached(START.plus(Duration.ofHours(24)).minusMillis(1))).isTrue();
		assertThat(code.limitReached(START.plus(Duration.ofHours(24)))).isFalse();
		assertThat(code.next("hash", START.plus(Duration.ofHours(24))).codesSent()).isOne();
	}

	@Test
	void theNextCodeStartsWithNoAttempts() {
		var used = new SentCode("hash", START, 5, 1, START, START);

		assertThat(used.usedUp()).isTrue();
		assertThat(used.next("other", START.plusSeconds(60)).usedUp()).isFalse();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "12345", "1234567", "12345a", " 12345", "\u0661\u0662\u0663\u0664\u0665\u0666" })
	void aCodeIsSixDigits(String value) {
		assertThatIllegalArgumentException().isThrownBy(() -> new VerificationCode(value))
			.withMessage("the code is not six digits");
	}

	@Test
	void theHashDependsOnTheRegistrationAndTheCodeIsNotPrinted() {
		var code = new VerificationCode("012345");
		var registration = UUID.randomUUID();

		assertThat(code.hashFor(registration)).hasSize(64)
			.isEqualTo(new VerificationCode("012345").hashFor(registration))
			.isNotEqualTo(code.hashFor(UUID.randomUUID()));
		assertThat(code).asString().doesNotContain("012345");
		assertThat(VerificationCode.random().value()).matches("[0-9]{6}");
	}

}
