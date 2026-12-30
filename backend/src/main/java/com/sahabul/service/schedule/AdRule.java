package com.sahabul.service.schedule;

import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdStatus;
import java.time.Duration;
import java.time.Instant;

/** İlan, maça 30 dakikadan az kalınca kapanır (FR-55). Bu kapanma tabloya yazılmaz, buradan hesaplanır. */
public final class AdRule {

	private static final Duration LIMIT = Duration.ofMinutes(30);

	private AdRule() {
	}

	/** Bu andan önce başlayan maçın ilanı kapanmıştır. */
	public static Instant earliestMatch(Instant now) {
		return now.plus(LIMIT);
	}

	public static boolean inTime(Instant startsAt, Instant now) {
		return !startsAt.isBefore(earliestMatch(now));
	}

	/** İlanın geçerli durumu. */
	public static AdStatus status(PlayerAd ad, Instant now) {
		return inTime(ad.getBooking().getStartsAt(), now) ? ad.getStatus() : AdStatus.CLOSED;
	}

}
