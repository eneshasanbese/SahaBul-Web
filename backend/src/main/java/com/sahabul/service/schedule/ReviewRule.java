package com.sahabul.service.schedule;

import com.sahabul.entity.Booking;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import java.time.Duration;
import java.time.Instant;

/**
 * Uygulamadan yapılan ve iptal edilmeyen rezervasyon, maç bitince değerlendirilebilir (Kural 7). Rezervasyonun daha
 * önce değerlendirilip değerlendirilmediğine bakmaz.
 */
public final class ReviewRule {

	public static final Duration MATCH_LENGTH = Duration.ofHours(1);

	private ReviewRule() {
	}

	public static boolean canReview(Booking booking, Instant now) {
		return booking.getSource() == BookingSource.APP && booking.getStatus() == BookingStatus.CONFIRMED
				&& matchEnded(booking.getStartsAt(), now);
	}

	public static boolean matchEnded(Instant startsAt, Instant now) {
		return !startsAt.plus(MATCH_LENGTH).isAfter(now);
	}

}
