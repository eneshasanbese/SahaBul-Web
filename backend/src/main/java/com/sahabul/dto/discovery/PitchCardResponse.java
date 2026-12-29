package com.sahabul.dto.discovery;

import java.math.BigDecimal;

/**
 * Arama ve favori listelerindeki saha. {@code slotPrice} yalnız tarih ve saatle aranınca doludur. Oyunculara
 * görünmeyen sahanın ({@code visible} false) fiyatları null'dır.
 */
public record PitchCardResponse(Long id, String businessName, String name, String districtName, Long coverPhotoId,
		BigDecimal averageRating, long reviewCount, BigDecimal lowestPrice, BigDecimal highestPrice,
		BigDecimal slotPrice, boolean visible) {
}
