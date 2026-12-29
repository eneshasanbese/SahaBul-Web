package com.sahabul.dto.discovery;

import java.time.Instant;

/** Yoruma yazılan cevap. İşletmenin cevabında {@code authorName} işletmenin adıdır. */
public record ReviewReplyResponse(Long id, String authorName, boolean businessReply, Instant createdAt, String text) {
}
