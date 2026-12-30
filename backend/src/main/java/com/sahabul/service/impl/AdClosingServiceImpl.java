package com.sahabul.service.impl;

import com.sahabul.entity.Booking;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.service.event.AdCancelledEvent;
import com.sahabul.service.interfaces.IAdClosingService;
import com.sahabul.service.schedule.AdRule;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class AdClosingServiceImpl implements IAdClosingService {

	private final PlayerAdRepository playerAdRepository;

	private final JoinRequestRepository joinRequestRepository;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	public void close(PlayerAd ad, AdCloseReason reason) {
		notifyPlayers(ad, closeAndDrop(ad, reason), false);
	}

	@Override
	public void bookingCancelled(Long bookingId) {
		for (PlayerAd ad : playerAdRepository.lockOfBooking(bookingId)) {
			List<Long> playerIds = new ArrayList<>();
			for (JoinRequest request : joinRequestRepository.findOfAd(ad.getId(), List.of(JoinRequestStatus.ACCEPTED))) {
				playerIds.add(request.getPlayer().getId());
			}
			if (ad.getStatus() != AdStatus.CLOSED) {
				playerIds.addAll(closeAndDrop(ad, AdCloseReason.BOOKING_CANCELLED));
			}
			notifyPlayers(ad, playerIds, true);
		}
	}

	@Override
	public void playerSuspended(Long playerId) {
		Instant now = clock.instant();
		for (PlayerAd ad : playerAdRepository.lockTouchedBy(playerId, AdRule.earliestMatch(now))) {
			if (ad.getBooking().getPlayer().getId().equals(playerId)) {
				close(ad, AdCloseReason.SUSPENDED);
			} else {
				dropRequest(ad, playerId, now);
			}
		}
	}

	/** İstek, ilanın kilidi beklenirken cevaplanmış olabilir; yalnız hâlâ bekliyorsa düşer. */
	private void dropRequest(PlayerAd ad, Long playerId, Instant now) {
		JoinRequest request = joinRequestRepository.findByAdIdAndPlayerId(ad.getId(), playerId).orElseThrow();
		if (request.getStatus() == JoinRequestStatus.PENDING) {
			request.setStatus(JoinRequestStatus.DROPPED);
			request.setStatusChangedAt(now);
		}
	}

	/**
	 * İlanı kapatır, cevap bekleyen istekleri düşürür ve bildirim alacak sahiplerini döndürür. Maça 30 dakikadan az
	 * kaldıysa istekler zaten düşmüş sayılır; kimse bildirim almaz.
	 */
	private List<Long> closeAndDrop(PlayerAd ad, AdCloseReason reason) {
		ad.setStatus(AdStatus.CLOSED);
		ad.setCloseReason(reason);

		Instant now = clock.instant();
		boolean inTime = AdRule.inTime(ad.getBooking().getStartsAt(), now);
		List<Long> playerIds = new ArrayList<>();
		for (JoinRequest request : joinRequestRepository.findOfAd(ad.getId(), List.of(JoinRequestStatus.PENDING))) {
			request.setStatus(JoinRequestStatus.DROPPED);
			request.setStatusChangedAt(now);
			if (inTime) {
				playerIds.add(request.getPlayer().getId());
			}
		}
		return playerIds;
	}

	private void notifyPlayers(PlayerAd ad, List<Long> playerIds, boolean matchCancelled) {
		if (playerIds.isEmpty()) {
			return;
		}
		Booking booking = ad.getBooking();
		Pitch pitch = booking.getPitch();
		eventPublisher.publishEvent(new AdCancelledEvent(ad.getId(), playerIds, matchCancelled,
				pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt()));
	}

}
