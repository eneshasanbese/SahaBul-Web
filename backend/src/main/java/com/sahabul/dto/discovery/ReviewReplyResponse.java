package com.sahabul.dto.discovery;

import java.time.Instant;

/**
 * Yoruma yazılan cevap. İşletmenin cevabında {@code authorName} işletmenin adıdır.
 * {@code complainable}: soran kişi şu an şikâyet edebilir; {@code complained}: şikâyet etmiş.
 */
public record ReviewReplyResponse(Long id, String authorName, boolean businessReply, Instant createdAt, String text,
		boolean complainable, boolean complained) {
}
