package com.sahabul.dto.pitch;

import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sahadaki bir işlemi engelleyen rezervasyon veya ayrılmış saat. Ayrılmış saatte {@code customerName},
 * rezervasyonda {@code holdExpiresAt} boştur.
 */
public record BookingConflictResponse(Long bookingId, BookingStatus status, BookingSource source, Instant startsAt,
		String customerName, BigDecimal price, Instant holdExpiresAt) {
}
