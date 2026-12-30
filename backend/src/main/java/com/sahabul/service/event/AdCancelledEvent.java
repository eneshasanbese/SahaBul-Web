package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.List;

/**
 * İlan iptal oldu; kime gideceği FR-58'deki tablodadır.
 *
 * @param matchCancelled rezervasyon iptal edildiği için mi; değilse yalnız ilan kapanmıştır
 */
public record AdCancelledEvent(Long adId, List<Long> playerIds, boolean matchCancelled, String businessName,
		String pitchName, Instant startsAt) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.AD_CANCELLED;
	}

	@Override
	public List<Long> recipientIds() {
		return playerIds;
	}

	@Override
	public Long targetId() {
		return adId;
	}

	@Override
	public String title() {
		return matchCancelled ? "Maç iptal edildi" : "İlan kapandı";
	}

	@Override
	public String body() {
		return NotificationTexts.match(NotificationTexts.pitch(businessName, pitchName), startsAt);
	}

}
