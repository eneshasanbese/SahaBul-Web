package com.sahabul.service.impl;

import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.service.interfaces.IAdClosingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class AdClosingServiceImpl implements IAdClosingService {

	private final PlayerAdRepository playerAdRepository;

	@Override
	public void close(PlayerAd ad, AdCloseReason reason) {
		ad.setStatus(AdStatus.CLOSED);
		ad.setCloseReason(reason);
	}

	@Override
	public void bookingCancelled(Long bookingId) {
		playerAdRepository.lockNotClosed(bookingId).ifPresent(ad -> close(ad, AdCloseReason.BOOKING_CANCELLED));
	}

}
