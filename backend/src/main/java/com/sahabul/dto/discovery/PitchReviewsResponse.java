package com.sahabul.dto.discovery;

import com.sahabul.dto.PageResponse;
import java.math.BigDecimal;

/** Saha yorumları ekranı (Ekran 9). Yorumu olmayan sahanın ortalaması null'dır. */
public record PitchReviewsResponse(String businessName, String pitchName, BigDecimal averageRating, long reviewCount,
		PageResponse<ReviewResponse> reviews) {
}
