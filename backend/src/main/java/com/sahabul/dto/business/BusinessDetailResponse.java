package com.sahabul.dto.business;

import com.sahabul.dto.pitch.PitchStatusResponse;
import com.sahabul.enums.BusinessStatus;
import java.time.Instant;
import java.util.List;

/** Yöneticinin gördüğü işletme ayrıntısı. */
public record BusinessDetailResponse(Long id, String name, BusinessStatus status, String ownerName, String ownerEmail,
		String phone, String districtName, String provinceName, String address, String taxNumber,
		String rejectionReason, Instant submittedAt, Instant decidedAt,
		List<PitchStatusResponse> pitches) {
}
