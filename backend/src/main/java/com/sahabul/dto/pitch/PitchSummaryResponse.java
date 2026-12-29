package com.sahabul.dto.pitch;

import java.math.BigDecimal;

/** İşletmenin saha listesindeki satır. Fotoğrafı veya yorumu olmayan sahada ilgili alan {@code null}'dır. */
public record PitchSummaryResponse(Long id, String name, boolean covered, int playersPerSide, PitchStatus status,
		Long coverPhotoId, BigDecimal averageRating, long reviewCount) {
}
