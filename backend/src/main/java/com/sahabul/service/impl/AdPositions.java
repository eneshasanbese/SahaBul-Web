package com.sahabul.service.impl;

import com.sahabul.dto.ad.AdPositionResponse;
import com.sahabul.entity.AdPosition;
import com.sahabul.repository.AdPositionRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.JoinRequestRepository.RequestCount;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** İlanların satırlarını kalan yerleriyle kurar; ilan sayısı ne olursa olsun iki sorgu çalışır. */
@Component
@RequiredArgsConstructor
public class AdPositions {

	private final AdPositionRepository adPositionRepository;

	private final JoinRequestRepository joinRequestRepository;

	/** Her ilanın satırları, yazılma sırasıyla; anahtar ilanın kimliğidir. */
	public Map<Long, List<AdPositionResponse>> of(Collection<Long> adIds) {
		Map<Long, Integer> acceptedCounts = new HashMap<>();
		for (RequestCount count : joinRequestRepository.countAcceptedByPosition(adIds)) {
			acceptedCounts.put(count.getId(), count.getTotal());
		}
		Map<Long, List<AdPositionResponse>> positions = new HashMap<>();
		for (AdPosition row : adPositionRepository.findOfAds(adIds)) {
			int openCount = row.getNeededCount() - acceptedCounts.getOrDefault(row.getId(), 0);
			positions.computeIfAbsent(row.getAd().getId(), adId -> new ArrayList<>())
					.add(new AdPositionResponse(row.getId(), row.getPosition(), row.getLevel(), row.getNeededCount(),
							openCount, row.getFeePerPerson()));
		}
		return positions;
	}

}
