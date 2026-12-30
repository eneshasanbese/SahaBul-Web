package com.sahabul.dto.complaint;

import com.sahabul.dto.discovery.ReviewReplyResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.ComplaintResult;
import java.time.Instant;

/**
 * Şikâyetin ayrıntısı. Kaldırılmış içerik de döner (FR-63).
 *
 * @param review yorum ve cevap şikâyetinde dolu; cevapları listelenmez
 * @param reply yalnız cevap şikâyetinde dolu
 * @param ad yalnız ilan şikâyetinde dolu
 * @param otherPendingCount aynı içeriğin bekleyen diğer şikâyetleri; sonuçlanmış şikâyette 0
 * @param replyPendingCount yorumun cevaplarına gelmiş bekleyen şikâyetler; yalnız bekleyen yorum şikâyetinde
 */
public record ComplaintDetailResponse(Long id, ComplaintType type, ComplaintReason reason, String description,
		String reporterName, Instant createdAt, ComplaintResult result, Instant resolvedAt, String businessName,
		String pitchName, ReviewResponse review, ReviewReplyResponse reply, ComplaintAdResponse ad,
		long otherPendingCount, long replyPendingCount) {
}
