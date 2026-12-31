package com.sahabul.agent;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Kalan süreyi ve yapay zekâya gönderilen istekleri sayar; sınır dolunca hata verir. */
class Budget {

	private final Limits limits;

	private final Clock clock;

	private final Instant start;

	private int requests;

	Budget(Limits limits, Clock clock) {
		this.limits = limits;
		this.clock = clock;
		this.start = clock.instant();
	}

	/** Her istekten önce çağrılır; yeniden denenen istek de sayılır. */
	void useRequest() {
		checkTime();
		if (requests == limits.requests()) {
			throw new LimitReachedException("Gemini'ye istek sınırı doldu (" + limits.requests() + ")");
		}
		requests++;
	}

	void checkTime() {
		if (!remaining().isPositive()) {
			throw new LimitReachedException("Süre sınırı doldu (" + limits.time().toMinutes() + " dakika)");
		}
	}

	Duration remaining() {
		return limits.time().minus(elapsed());
	}

	Duration elapsed() {
		return Duration.between(start, clock.instant());
	}

	int requests() {
		return requests;
	}

	Limits limits() {
		return limits;
	}

	/** Süre veya istek sınırı doldu. Ajan durur ama o ana kadarki işi geçerlidir. */
	static class LimitReachedException extends RuntimeException {

		LimitReachedException(String message) {
			super(message);
		}

	}

}
