package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** İşletme veya yönetici rezervasyonu iptal etti; oyuncuya bildirilir (FR-58). */
public record BookingCancelledEvent(Long bookingId, Long playerId, String businessName, String pitchName,
		Instant startsAt) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.BOOKING_CANCELLED;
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
		return "Rezervasyonun iptal edildi";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
