package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.config.BookingProperties;
import com.sahabul.dto.booking.HoldRequest;
import com.sahabul.dto.booking.HoldResponse;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.exception.UnauthorizedException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IHoldService;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.interfaces.ISlotService;
import com.sahabul.service.schedule.CancellationRule;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.SlotPrices;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class HoldServiceImpl implements IHoldService {

	private final IPitchScheduleService pitchScheduleService;

	private final IPitchVisibilityService pitchVisibilityService;

	private final ISlotService slotService;

	private final BookingRepository bookingRepository;

	private final UserRepository userRepository;

	private final BookingProperties bookingProperties;

	private final TransactionTemplate transactions;

	private final Clock clock;

	/** İki ayrı transaction'dır: ikincisi hata alırsa birincisinin boşalttığı ayırma geri gelmez. */
	@Override
	public HoldResponse hold(CurrentUser currentUser, HoldRequest request) {
		transactions.executeWithoutResult(transaction -> bookingRepository.releaseHolds(currentUser.userId()));
		return transactions.execute(transaction -> createHold(currentUser.userId(), request));
	}

	@Override
	@Transactional
	public void release(CurrentUser currentUser, Long bookingId) {
		Booking booking = bookingRepository.lockOwn(bookingId, currentUser.userId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (booking.getStatus() == BookingStatus.CONFIRMED) {
			throw new ConflictException(ErrorCode.BOOKING_ALREADY_PAID);
		}
		if (booking.getStatus() == BookingStatus.HELD) {
			booking.setStatus(BookingStatus.EXPIRED);
		}
	}

	private HoldResponse createHold(Long playerId, HoldRequest request) {
		User player = userRepository.lockActivePlayer(playerId)
				.orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHENTICATED));
		// Saha önce kilitlenir; görünürlüğüne kilitten sonra bakılır
		pitchScheduleService.lock(request.pitchId());
		Pitch pitch = pitchVisibilityService.requireVisible(request.pitchId());
		OpenSlot slot = slotService.lockBookable(pitch.getId(), request.startsAt());

		// Kilit beklenmiş olabilir; 5 dakika şimdi başlar
		Instant now = clock.instant();
		Duration holdTime = Duration.ofMinutes(bookingProperties.holdMinutes());
		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setPlayer(player);
		booking.setSource(BookingSource.APP);
		booking.setStatus(BookingStatus.HELD);
		booking.setStartsAt(slot.startsAt());
		// Görünen sahanın fiyatları tamdır
		booking.setPrice(SlotPrices.of(pitch, slot).orElseThrow());
		booking.setHoldExpiresAt(now.plus(holdTime));
		bookingRepository.save(booking);

		Business business = pitch.getBusiness();
		return new HoldResponse(booking.getId(), business.getName(), pitch.getName(), business.getDistrict().getName(),
				booking.getStartsAt(), booking.getPrice(), holdTime.toSeconds(),
				!CancellationRule.playerCanCancel(booking.getStartsAt(), now));
	}

}
