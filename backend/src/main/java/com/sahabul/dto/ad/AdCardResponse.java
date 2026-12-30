package com.sahabul.dto.ad;

import com.sahabul.enums.AdStatus;
import java.time.Instant;
import java.util.List;

/**
 * Listelerdeki ilan kartı.
 *
 * @param pendingRequestCount cevap bekleyen istek sayısı; yalnız ilan sahibinin listesinde dolu
 */
public record AdCardResponse(Long id, AdStatus status, String businessName, String pitchName, String districtName,
		Instant startsAt, Integer pendingRequestCount, List<AdPositionResponse> positions) {
}
