package com.sahabul.service.impl;

import com.sahabul.dto.pitch.BookingConflictResponse;
import com.sahabul.entity.Booking;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.service.interfaces.IPitchScheduleService;
import java.time.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PitchScheduleServiceImpl implements IPitchScheduleService {

	private final PitchRepository pitchRepository;

	private final BookingRepository bookingRepository;

	private final Clock clock;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock(Long pitchId) {
		pitchRepository.lockById(pitchId).orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		bookingRepository.expireHolds(pitchId, clock.instant());
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public List<BookingConflictResponse> upcoming(Long pitchId) {
		return bookingRepository.findUpcoming(pitchId, clock.instant()).stream().map(this::toResponse).toList();
	}

	private BookingConflictResponse toResponse(Booking booking) {
		boolean held = booking.getStatus() == BookingStatus.HELD;
		return new BookingConflictResponse(booking.getId(), booking.getStatus(), booking.getSource(),
				booking.getStartsAt(), held ? null : customerName(booking), booking.getPrice(),
				held ? booking.getHoldExpiresAt() : null);
	}

	private String customerName(Booking booking) {
		return booking.getSource() == BookingSource.PHONE
				? booking.getCustomerName()
				: booking.getPlayer().getFullName();
	}

}
