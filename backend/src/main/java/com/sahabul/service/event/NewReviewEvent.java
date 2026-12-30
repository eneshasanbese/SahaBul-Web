package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.util.List;

/** Oyuncu oynadığı sahayı değerlendirdi; yalnız işletmenin sahibine bildirilir (FR-58). */
public record NewReviewEvent(Long reviewId, Long ownerId, String pitchName) implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.NEW_REVIEW;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(ownerId);
	}

	@Override
	public Long targetId() {
		return reviewId;
	}

	@Override
	public String title() {
		return "Yeni yorum yapıldı";
	}

	@Override
	public String body() {
		return pitchName;
	}

}
