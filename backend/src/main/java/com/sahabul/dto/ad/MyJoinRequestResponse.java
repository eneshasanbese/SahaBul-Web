package com.sahabul.dto.ad;

import com.sahabul.enums.JoinRequestStatus;
import java.time.Instant;

/**
 * İlana bakan oyuncunun kendi isteği.
 *
 * @param matchCancelled rezervasyon iptal edildi; kabul edilmiş istek yine {@code ACCEPTED} kalır
 * @param ownerPhone ilan sahibinin telefonu; yalnız istek kabul edilmişken dolu (FR-53)
 */
public record MyJoinRequestResponse(Long id, Long positionId, JoinRequestStatus status, Instant createdAt,
		boolean matchCancelled, String ownerPhone) {
}
