package com.sahabul.dto.booking;

import com.sahabul.enums.AdStatus;
import com.sahabul.enums.UserRole;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Oyuncunun listesindeki bir rezervasyon.
 *
 * @param cancelledByRole yalnız iptal edilmişse dolu
 * @param rating oyuncunun verdiği puan; yoksa veya yorumu kaldırıldıysa {@code null}
 * @param reviewable oyuncu maçı şu an değerlendirebilir mi
 * @param adStatus gelecek maçın açık veya dolmuş ilanının durumu; yoksa {@code null}
 */
public record BookingCardResponse(Long id, String businessName, String pitchName, String districtName,
		Instant startsAt, BigDecimal price, UserRole cancelledByRole, Integer rating, boolean reviewable,
		AdStatus adStatus) {
}
