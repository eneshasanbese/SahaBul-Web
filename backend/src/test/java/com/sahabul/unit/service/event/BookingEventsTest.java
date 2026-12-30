package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.BookingConfirmedEvent;
import com.sahabul.service.event.NewBookingEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BookingEventsTest {

	private static final Long BOOKING_ID = 40L;

	/** Türkiye saatiyle 26 Aralık cumartesi 21:00 */
	private static final Instant MATCH = Instant.parse("2026-12-26T18:00:00Z");

	@Test
	@DisplayName("Kesinleşme bildirimi oyuncuya işletme ve saha adıyla gider, rezervasyonu açar (FR-58)")
	void tellsPlayer() {
		BookingConfirmedEvent event = new BookingConfirmedEvent(BOOKING_ID, 7L, "Merkez Halı Saha", "A Sahası", MATCH);

		assertThat(event.type()).isEqualTo(NotificationType.BOOKING_CONFIRMED);
		assertThat(event.recipientIds()).containsExactly(7L);
		assertThat(event.targetId()).isEqualTo(BOOKING_ID);
		assertThat(event.title()).isEqualTo("Rezervasyonun kesinleşti");
		assertThat(event.body()).isEqualTo("Merkez Halı Saha · A Sahası, Cmt 26 Ara, 21:00");
	}

	@Test
	@DisplayName("Yeni rezervasyon bildirimi işletmeye yalnız saha adıyla gider, rezervasyonu açar (FR-58)")
	void tellsBusiness() {
		NewBookingEvent event = new NewBookingEvent(BOOKING_ID, List.of(8L, 9L), "A Sahası", MATCH);

		assertThat(event.type()).isEqualTo(NotificationType.NEW_BOOKING);
		assertThat(event.recipientIds()).containsExactly(8L, 9L);
		assertThat(event.targetId()).isEqualTo(BOOKING_ID);
		assertThat(event.title()).isEqualTo("Yeni rezervasyon");
		assertThat(event.body()).isEqualTo("A Sahası, Cmt 26 Ara, 21:00");
	}

}
