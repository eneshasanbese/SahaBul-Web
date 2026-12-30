package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.math.BigDecimal;
import java.util.List;

/** İptal edilen rezervasyonun ücreti iade edildi; oyuncuya bildirilir (FR-58). */
public record RefundIssuedEvent(Long bookingId, Long playerId, BigDecimal amount) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.REFUND_ISSUED;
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
		return "Ücretin iade edildi";
	}

	@Override
	public String body() {
		return NotificationTexts.money(amount) + " kartına iade edildi.";
	}

}
