package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/** Kabul edilmiş oyuncu vazgeçti; ilan sahibine bildirilir (FR-58). */
public record ParticipantLeftEvent(Long adId, Long ownerId, String businessName, String pitchName, Instant startsAt)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.PARTICIPANT_LEFT;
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
		return "Bir oyuncu maçtan vazgeçti";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
