package com.sahabul.dto.booking;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Ödeme için ayrılan saat. {@code remainingSeconds} geri sayımın başlangıcıdır; {@code nonRefundable}, maça
 * 3 saatten az kaldığını ve ödemek için onay gerektiğini bildirir (FR-28, FR-29).
 */
public record HoldResponse(Long id, String businessName, String pitchName, String districtName, Instant startsAt,
		BigDecimal price, long remainingSeconds, boolean nonRefundable) {
}
