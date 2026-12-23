package net.liqidator.app.shared.messaging;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class MessageMetadataTest {

	@Test
	void startCreatesANewMessageIdForTheProcess() {
		var now = Instant.parse("2026-12-23T10:00:00Z");
		var process = UUID.randomUUID();
		var clock = Clock.fixed(now, ZoneOffset.UTC);

		var first = MessageMetadata.start(process, clock);

		assertThat(first).isEqualTo(new MessageMetadata(first.messageId(), process, null, now));
		assertThat(MessageMetadata.start(process, clock).messageId()).isNotEqualTo(first.messageId());
	}

	@Test
	void theCorrelationIdIsRequired() {
		assertThatNullPointerException().isThrownBy(() -> MessageMetadata.start(null, Clock.systemUTC()));
	}

}
