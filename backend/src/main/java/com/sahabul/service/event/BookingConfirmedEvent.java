package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** Ödeme alındı, rezervasyon kesinleşti; oyuncuya bildirilir (FR-58). */
public record BookingConfirmedEvent(Long bookingId, Long playerId, String businessName, String pitchName,
		Instant startsAt) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.BOOKING_CONFIRMED;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(playerId);
	}

	@Override
	public Long targetId() {
		return bookingId;
	}

	@Override
	public String title() {
		return "Rezervasyonun kesinleşti";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
