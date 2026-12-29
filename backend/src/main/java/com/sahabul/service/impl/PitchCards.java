package com.sahabul.service.impl;

import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.repository.PitchPhotoRepository;
import com.sahabul.repository.PitchPhotoRepository.Cover;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.ReviewRepository.Rating;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Arama ve favori listelerinin ortak saha kartını kurar. Sorgu sayısı saha sayısına bağlı değildir. */
@Component
@RequiredArgsConstructor
class PitchCards {

	private final PitchRepository pitchRepository;

	private final PitchPhotoRepository pitchPhotoRepository;

	private final ReviewRepository reviewRepository;

	private final IPitchVisibilityService pitchVisibilityService;

	/** Sahaları işletmeleriyle okur; kimliklerin sırasını korur. */
	List<Pitch> load(List<Long> pitchIds) {
		Map<Long, Pitch> pitches = new HashMap<>();
		for (Pitch pitch : pitchRepository.findWithBusiness(pitchIds)) {
			pitches.put(pitch.getId(), pitch);
		}
		return pitchIds.stream().map(pitches::get).toList();
	}

	/** Kartlar, sahaların sırasıyla. {@code slotPrices} seçilen saatin fiyatlarıdır; saat seçilmediyse boştur. */
	List<PitchCardResponse> of(List<Pitch> pitches, Map<Long, BigDecimal> slotPrices) {
		List<Long> pitchIds = pitches.stream().map(Pitch::getId).toList();
		Map<Long, Long> covers = new HashMap<>();
		for (Cover cover : pitchPhotoRepository.findCovers(pitchIds)) {
			covers.put(cover.getPitchId(), cover.getPhotoId());
		}
		Map<Long, Rating> ratings = new HashMap<>();
		for (Rating rating : reviewRepository.ratings(pitchIds)) {
			ratings.put(rating.getPitchId(), rating);
		}
		return pitches.stream()
				.map(pitch -> toCard(pitch, covers.get(pitch.getId()), ratings.get(pitch.getId()),
						slotPrices.get(pitch.getId())))
				.toList();
	}

	private PitchCardResponse toCard(Pitch pitch, Long coverPhotoId, Rating rating, BigDecimal slotPrice) {
		Business business = pitch.getBusiness();
		boolean visible = pitchVisibilityService.isVisible(pitch);
		BigDecimal lowestPrice = null;
		BigDecimal highestPrice = null;
		if (visible) {
			List<BigDecimal> prices = List.of(pitch.getWeekdayDayPrice(), pitch.getWeekdayEveningPrice(),
					pitch.getWeekendDayPrice(), pitch.getWeekendEveningPrice());
			lowestPrice = Collections.min(prices);
			highestPrice = Collections.max(prices);
		}
		return new PitchCardResponse(pitch.getId(), business.getName(), pitch.getName(),
				business.getDistrict().getName(), coverPhotoId, rating == null ? null : rating.getAverageRating(),
				rating == null ? 0 : rating.getReviewCount(), lowestPrice, highestPrice, slotPrice, visible);
	}

}
