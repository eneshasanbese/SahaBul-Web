package com.sahabul.service.impl;

import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.service.interfaces.ISlotService;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.util.TurkeyTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SlotServiceImpl implements ISlotService {

	private final IPitchScheduleService pitchScheduleService;

	private final IPitchHoursService pitchHoursService;

	private final BookingRepository bookingRepository;

	private final SlotClosureRepository slotClosureRepository;

	private final Clock clock;

	/** Süresi dolmuş ayırmaları kilit kapatır; bu yüzden dolu saat aranırken süreye bakılmaz. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public OpenSlot lockBookable(Long pitchId, Instant startsAt) {
		pitchScheduleService.lock(pitchId);
		OpenSlot slot = requireSelectable(pitchHoursService.load(List.of(pitchId)).get(pitchId), startsAt);
		if (slotClosureRepository.existsByPitchIdAndStartsAt(pitchId, startsAt)
				|| bookingRepository.existsActive(pitchId, startsAt)) {
			throw new ConflictException(ErrorCode.SLOT_TAKEN);
		}
		return slot;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public OpenSlot requireSelectable(PitchHours hours, Instant startsAt) {
		Instant now = clock.instant();
		LocalDate lastDate = TurkeyTime.dateOf(now).plusDays(DAYS_AHEAD);
		return hours.slotAt(startsAt)
				.filter(slot -> slot.startsAt().isAfter(now) && !slot.date().isAfter(lastDate))
				.orElseThrow(() -> new ConflictException(ErrorCode.SLOT_NOT_BOOKABLE));
	}

}
