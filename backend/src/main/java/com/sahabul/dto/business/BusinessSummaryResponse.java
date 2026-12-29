package com.sahabul.dto.business;

import java.time.Instant;

/** Yöneticinin işletme listesindeki satır. */
public record BusinessSummaryResponse(Long id, String name, String districtName, String provinceName, String ownerName,
		boolean ownerSuspended, long pitchCount, Instant submittedAt, Instant decidedAt) {
}
