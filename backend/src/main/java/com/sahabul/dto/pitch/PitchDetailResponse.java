package com.sahabul.dto.pitch;

import java.math.BigDecimal;
import java.util.List;

/** İşletmenin gördüğü saha ayrıntısı. {@code prices}, fiyatlardan biri bile eksikse {@code null}'dır. */
public record PitchDetailResponse(Long id, String name, String description, boolean covered, int playersPerSide,
		boolean hasShower, boolean hasParking, PitchStatus status, boolean hoursMissing, boolean pricesMissing,
		PitchPrices prices, List<Long> photoIds, BigDecimal averageRating, long reviewCount) {
}
