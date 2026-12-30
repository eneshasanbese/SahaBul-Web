package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** İlan sahibi isteği reddetti; isteği gönderene bildirilir (FR-58). */
public record JoinRequestRejectedEvent(Long adId, Long playerId, String businessName, String pitchName, Instant startsAt)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.JOIN_REQUEST_REJECTED;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(playerId);
	}

	@Override
	public Long targetId() {
		return adId;
	}

	@Override
	public String title() {
		return "İsteğin reddedildi";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
