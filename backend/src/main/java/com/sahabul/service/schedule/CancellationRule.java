package com.sahabul.service.schedule;

import java.time.Duration;
import java.time.Instant;

/** Oyuncu rezervasyonunu maça en az 3 saat kala iptal edebilir (FR-41). */
public final class CancellationRule {

	private static final Duration LIMIT = Duration.ofHours(3);

	private CancellationRule() {
	}

	public static boolean playerCanCancel(Instant startsAt, Instant now) {
		return !now.plus(LIMIT).isAfter(startsAt);
	}

}
