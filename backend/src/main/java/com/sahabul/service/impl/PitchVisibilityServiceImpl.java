package com.sahabul.service.impl;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.PitchRepository;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.schedule.SlotPrices;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PitchVisibilityServiceImpl implements IPitchVisibilityService {

	private final PitchRepository pitchRepository;

	@Override
	public boolean isVisible(Pitch pitch) {
		Business business = pitch.getBusiness();
		return pitch.isPublished() && !SlotPrices.missing(pitch) && business.getStatus() == BusinessStatus.APPROVED
				&& business.getOwner().getSuspendedAt() == null;
	}

	@Override
	@Transactional(readOnly = true)
	public Pitch requireVisible(Long pitchId) {
		return pitchRepository.findWithBusiness(List.of(pitchId)).stream()
				.filter(this::isVisible)
				.findFirst()
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

}
