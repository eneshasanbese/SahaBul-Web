package com.sahabul.dto.discovery;

import com.sahabul.dto.pitch.PitchPrices;
import java.math.BigDecimal;
import java.util.List;

/** Saha sayfası (Ekran 8). {@code favorite} yalnız sahayı favorisine eklemiş oyuncuda true'dur. */
public record PitchPageResponse(Long id, String businessName, String name, String description, boolean covered,
		int playersPerSide, boolean hasShower, boolean hasParking, String address, String districtName,
		String provinceName, PitchPrices prices, List<Long> photoIds, BigDecimal averageRating, long reviewCount,
		boolean favorite, List<ReviewResponse> latestReviews) {
}
