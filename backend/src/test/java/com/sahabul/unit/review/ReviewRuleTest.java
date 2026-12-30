package com.sahabul.unit.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.service.schedule.ReviewRule;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReviewRuleTest {

	private static final Instant MATCH = Instant.parse("2026-12-28T17:00:00Z");

	/** Maç 1 saat sürer. */
	private static final Instant MATCH_END = Instant.parse("2026-12-28T18:00:00Z");

	@Test
	@DisplayName("Maç biter bitmez değerlendirilebilir (FR-45)")
	void allowsAtMatchEnd() {
		Booking booking = booking(BookingSource.APP, BookingStatus.CONFIRMED);

		assertThat(ReviewRule.canReview(booking, MATCH_END)).isTrue();
	}

	@Test
	@DisplayName("Maçın bitmesine bir saniye kala değerlendirilemez (FR-45)")
	void rejectsBeforeMatchEnd() {
		Booking booking = booking(BookingSource.APP, BookingStatus.CONFIRMED);

		assertThat(ReviewRule.canReview(booking, MATCH_END.minusSeconds(1))).isFalse();
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyon değerlendirilemez (FR-45)")
	void rejectsCancelledBooking() {
		Booking booking = booking(BookingSource.APP, BookingStatus.CANCELLED);

		assertThat(ReviewRule.canReview(booking, MATCH_END)).isFalse();
	}

	@Test
	@DisplayName("Telefonla girilmiş rezervasyon değerlendirilemez (FR-45)")
	void rejectsPhoneBooking() {
		Booking booking = booking(BookingSource.PHONE, BookingStatus.CONFIRMED);

		assertThat(ReviewRule.canReview(booking, MATCH_END)).isFalse();
	}

	private Booking booking(BookingSource source, BookingStatus status) {
		Booking booking = new Booking();
		booking.setSource(source);
		booking.setStatus(status);
		booking.setStartsAt(MATCH);
		return booking;
	}

}
