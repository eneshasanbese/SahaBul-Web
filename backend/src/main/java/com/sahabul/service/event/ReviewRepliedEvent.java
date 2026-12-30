package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.util.List;

/** Oyuncunun yorumuna başkası cevap yazdı; yorumu yazana bildirilir (FR-58). */
public record ReviewRepliedEvent(Long reviewId, Long reviewerId, String businessName, String pitchName)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.REVIEW_REPLIED;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(reviewerId);
	}

	@Override
	public Long targetId() {
		return reviewId;
	}

	@Override
	public String title() {
		return "Yorumuna cevap geldi";
	}

	@Override
	public String body() {
		return NotificationTexts.pitch(businessName, pitchName);
	}

}
