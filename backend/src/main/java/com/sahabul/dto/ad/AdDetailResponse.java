package com.sahabul.dto.ad;

import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import java.time.Instant;
import java.util.List;

/**
 * İlanın ayrıntısı. İlanı açanın yalnız adı döner; telefonu ve e-postası dönmez (FR-53).
 *
 * @param own ilanı soran oyuncu mu açtı
 * @param closeReason ilan yalnız maça 30 dakikadan az kaldığı için kapandıysa {@code null}
 */
public record AdDetailResponse(Long id, boolean own, String ownerName, AdStatus status, AdCloseReason closeReason,
		String businessName, String pitchName, String districtName, String provinceName, Instant startsAt, String note,
		List<AdPositionResponse> positions) {
}
