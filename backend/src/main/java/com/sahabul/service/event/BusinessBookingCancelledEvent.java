package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** Oyuncu veya yönetici rezervasyonu iptal etti; sahibe ve çalışanlara bildirilir (FR-58). */
public record BusinessBookingCancelledEvent(Long bookingId, List<Long> recipientIds, String pitchName,
		Instant startsAt) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.BOOKING_CANCELLED_FOR_BUSINESS;
	}

	@Override
	public Long targetId() {
		return bookingId;
	}

	@Override
	public String title() {
		return "Rezervasyon iptal edildi";
	}

	@Override
	public String body() {
		return NotificationTexts.match(pitchName, startsAt);
	}

}
