package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.BookingCancelledEvent;
import com.sahabul.service.event.BusinessBookingCancelledEvent;
import com.sahabul.service.event.RefundIssuedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CancellationEventsTest {

	private static final Long BOOKING_ID = 40L;

	/** Türkiye saatiyle 26 Aralık cumartesi 21:00 */
	private static final Instant MATCH = Instant.parse("2026-12-26T18:00:00Z");

	@Test
	@DisplayName("İptal bildirimi oyuncuya işletme ve saha adıyla gider, rezervasyonu açar (FR-58)")
	void tellsPlayer() {
		BookingCancelledEvent event = new BookingCancelledEvent(BOOKING_ID, 7L, "Merkez Halı Saha", "A Sahası", MATCH);

		assertThat(event.type()).isEqualTo(NotificationType.BOOKING_CANCELLED);
		assertThat(event.recipientIds()).containsExactly(7L);
		assertThat(event.targetId()).isEqualTo(BOOKING_ID);
		assertThat(event.title()).isEqualTo("Rezervasyonun iptal edildi");
		assertThat(event.body()).isEqualTo("Merkez Halı Saha · A Sahası, Cmt 26 Ara, 21:00");
	}

	@Test
	@DisplayName("İade bildiriminde iade edilen tutar yazar (FR-58)")
	void tellsRefund() {
		RefundIssuedEvent event = new RefundIssuedEvent(BOOKING_ID, 7L, new BigDecimal("1500.00"));

		assertThat(event.type()).isEqualTo(NotificationType.REFUND_ISSUED);
		assertThat(event.recipientIds()).containsExactly(7L);
		assertThat(event.targetId()).isEqualTo(BOOKING_ID);
		assertThat(event.title()).isEqualTo("Ücretin iade edildi");
		assertThat(event.body()).isEqualTo("1.500 TL kartına iade edildi.");
	}

	@Test
	@DisplayName("İptal bildirimi işletmeye yalnız saha adıyla gider, rezervasyonu açar (FR-58)")
	void tellsBusiness() {
		BusinessBookingCancelledEvent event = new BusinessBookingCancelledEvent(BOOKING_ID, List.of(8L, 9L), "A Sahası",
				MATCH);

		assertThat(event.type()).isEqualTo(NotificationType.BOOKING_CANCELLED_FOR_BUSINESS);
		assertThat(event.recipientIds()).containsExactly(8L, 9L);
		assertThat(event.targetId()).isEqualTo(BOOKING_ID);
		assertThat(event.title()).isEqualTo("Rezervasyon iptal edildi");
		assertThat(event.body()).isEqualTo("A Sahası, Cmt 26 Ara, 21:00");
	}

}
