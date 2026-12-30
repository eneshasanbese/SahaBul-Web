package com.sahabul.dto.discovery;

import java.time.Instant;
import java.util.List;

/**
 * Yorum ve eskiden yeniye cevapları.
 * {@code complainable}: soran kişi şu an şikâyet edebilir; {@code complained}: şikâyet etmiş.
 */
public record ReviewResponse(Long id, String authorName, Instant createdAt, int rating, String comment,
		boolean complainable, boolean complained, List<ReviewReplyResponse> replies) {
}
