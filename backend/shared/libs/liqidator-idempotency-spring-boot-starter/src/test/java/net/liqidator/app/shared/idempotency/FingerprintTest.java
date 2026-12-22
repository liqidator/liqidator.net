package net.liqidator.app.shared.idempotency;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FingerprintTest {

	@Test
	void sameValuesGiveTheSameSha256() {
		assertThat(Fingerprint.of("a", "b")).isEqualTo(Fingerprint.of("a", "b")).matches("[0-9a-f]{64}");
	}

	@Test
	void valuesDoNotRunIntoEachOther() {
		assertThat(Fingerprint.of("ab", "c")).isNotEqualTo(Fingerprint.of("a", "bc"));
	}

	@Test
	void nullIsNotAnEmptyString() {
		assertThat(Fingerprint.of("a", null)).isNotEqualTo(Fingerprint.of("a", ""));
	}

}
