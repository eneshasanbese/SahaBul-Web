package com.sahabul.dto.complaint;

import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.ComplaintResult;
import java.time.Instant;

/**
 * Yöneticinin listesindeki şikâyet.
 *
 * @param authorName içeriği yazan; işletme cevabında işletmenin adı
 * @param text yorum, cevap veya ilanın notu; notsuz ilanda {@code null}
 * @param startsAt yalnız ilanda dolu: maçın başlangıcı
 */
public record ComplaintCardResponse(Long id, ComplaintType type, ComplaintReason reason, String reporterName,
		Instant createdAt, ComplaintResult result, Instant resolvedAt, String authorName, String text,
		String businessName, Instant startsAt) {
}
