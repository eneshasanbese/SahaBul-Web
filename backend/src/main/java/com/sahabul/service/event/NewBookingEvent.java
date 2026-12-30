package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** Oyuncu uygulamadan rezervasyon yaptı; sahibe ve çalışanlara bildirilir (FR-58). */
public record NewBookingEvent(Long bookingId, List<Long> recipientIds, String pitchName, Instant startsAt)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.NEW_BOOKING;
	}

	@Override
	public Long targetId() {
		return bookingId;
	}

	@Override
	public String title() {
		return "Yeni rezervasyon";
	}

	@Override
	public String body() {
		return NotificationTexts.match(pitchName, startsAt);
	}

}
