package com.sahabul.dto.discovery;

import java.time.Instant;
import java.util.List;

/** Yorum ve eskiden yeniye cevapları. */
public record ReviewResponse(Long id, String authorName, Instant createdAt, int rating, String comment,
		List<ReviewReplyResponse> replies) {
}
