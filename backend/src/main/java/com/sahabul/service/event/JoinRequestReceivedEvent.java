package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** İlana katılma isteği geldi; ilan sahibine bildirilir (FR-58). */
public record JoinRequestReceivedEvent(Long adId, Long ownerId, String businessName, String pitchName, Instant startsAt)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.JOIN_REQUEST_RECEIVED;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(ownerId);
	}

	@Override
	public Long targetId() {
		return adId;
	}

	@Override
	public String title() {
		return "İlanına istek geldi";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
