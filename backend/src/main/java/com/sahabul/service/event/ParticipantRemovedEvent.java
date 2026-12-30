package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** İlan sahibi kabul ettiği oyuncuyu çıkardı; oyuncuya bildirilir (FR-58). */
public record ParticipantRemovedEvent(Long adId, Long playerId, String businessName, String pitchName, Instant startsAt)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.PARTICIPANT_REMOVED;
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
		return "Maçtan çıkarıldın";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
