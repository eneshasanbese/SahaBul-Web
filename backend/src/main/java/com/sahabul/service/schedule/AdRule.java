package com.sahabul.service.schedule;

import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.JoinRequestStatus;
import java.time.Duration;
import java.time.Instant;

/**
 * İlan, maça 30 dakikadan az kalınca kapanır ve cevap bekleyen istekleri düşer (FR-55). İkisi de tabloya yazılmaz,
 * buradan hesaplanır. Katılım son 1 saatte değiştirilemez (FR-54, FR-72).
 */
public final class AdRule {

	private static final Duration LIMIT = Duration.ofMinutes(30);

	private static final Duration PARTICIPATION_LIMIT = Duration.ofHours(1);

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

	/** İsteğin geçerli durumu. */
	public static JoinRequestStatus status(JoinRequest request, Instant now) {
		boolean dropped = request.getStatus() == JoinRequestStatus.PENDING
				&& !inTime(request.getAd().getBooking().getStartsAt(), now);
		return dropped ? JoinRequestStatus.DROPPED : request.getStatus();
	}

	/** Maça 1 saatten az mı kaldı? Maç başlayınca da {@code true} kalır. */
	public static boolean lastHour(Instant startsAt, Instant now) {
		return startsAt.isBefore(now.plus(PARTICIPATION_LIMIT));
	}

}
