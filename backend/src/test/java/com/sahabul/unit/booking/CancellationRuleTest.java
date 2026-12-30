package com.sahabul.unit.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.service.schedule.CancellationRule;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CancellationRuleTest {

	private static final Instant MATCH = Instant.parse("2026-12-28T17:00:00Z");

	@Test
	@DisplayName("Maça tam 3 saat kala oyuncu iptal edebilir (FR-41)")
	void allowsAtThreeHours() {
		assertThat(CancellationRule.playerCanCancel(MATCH, Instant.parse("2026-12-28T14:00:00Z"))).isTrue();
	}

	@Test
	@DisplayName("Maça 3 saatten bir saniye az kalınca oyuncu iptal edemez (FR-29, FR-41)")
	void rejectsAfterThreeHours() {
		assertThat(CancellationRule.playerCanCancel(MATCH, Instant.parse("2026-12-28T14:00:01Z"))).isFalse();
	}

}
