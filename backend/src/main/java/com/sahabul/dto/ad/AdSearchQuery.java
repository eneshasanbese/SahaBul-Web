package com.sahabul.dto.ad;

import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import java.time.LocalDate;

/** İlan aramasının filtreleri (FR-50). Hepsi isteğe bağlıdır; {@code date}, maçın Türkiye'deki günüdür. */
public record AdSearchQuery(Long provinceId, Long districtId, LocalDate date, PlayerPosition position,
		PlayerLevel level) {
}
