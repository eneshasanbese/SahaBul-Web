package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.calendar.CalendarDayResponse;
import com.sahabul.dto.calendar.CalendarPitchResponse;
import com.sahabul.dto.calendar.CalendarResponse;
import com.sahabul.dto.calendar.CalendarSlotResponse;
import com.sahabul.dto.calendar.ClosureRequest;
import com.sahabul.dto.calendar.PhoneBookingRequest;
import com.sahabul.dto.calendar.PhoneBookingResponse;
import com.sahabul.dto.pitch.BookingConflictResponse;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.SlotClosure;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.ICalendarService;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.service.interfaces.ISlotService;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.service.schedule.SlotPrices;
import com.sahabul.util.TurkeyTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CalendarServiceImpl implements ICalendarService {

	/** Takvimde geriye gidilebilen gün sayısı (FR-30). */
	private static final int MAX_DAYS_BACK = 30;

	private final IBusinessAccessService businessAccessService;

	private final IPitchScheduleService pitchScheduleService;

	private final IPitchHoursService pitchHoursService;

	private final ISlotService slotService;

	private final BusinessRepository businessRepository;

	private final PitchRepository pitchRepository;

	private final BookingRepository bookingRepository;

	private final SlotClosureRepository slotClosureRepository;

	private final UserRepository userRepository;

	private final Clock clock;

	// Okuma

	@Override
	@Transactional(readOnly = true)
	public CalendarResponse ownCalendar(CurrentUser currentUser) {
		return calendarOf(businessAccessService.calendarBusinessId(currentUser));
	}

	@Override
	@Transactional(readOnly = true)
	public CalendarResponse calendarOf(Long businessId) {
		Business business = businessRepository.findWithDetails(businessId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		List<CalendarPitchResponse> pitches = pitchRepository.findByBusinessIdOrderById(businessId).stream()
				.map(pitch -> new CalendarPitchResponse(pitch.getId(), pitch.getName()))
				.toList();
		return new CalendarResponse(business.getName(), business.getOwner().getSuspendedAt() != null, pitches);
	}

	/** Boş saatlerin üstüne kapalı saatler, onların üstüne rezervasyonlar yazılır. */
	@Override
	@Transactional(readOnly = true)
	public CalendarDayResponse day(CurrentUser currentUser, Long pitchId, LocalDate wantedDate) {
		businessAccessService.requireCalendar(currentUser, pitchId);
		Instant now = clock.instant();
		LocalDate today = TurkeyTime.dateOf(now);
		LocalDate date = wantedDate == null ? today : wantedDate;
		if (date.isBefore(today.minusDays(MAX_DAYS_BACK)) || date.isAfter(today.plusDays(ISlotService.DAYS_AHEAD))) {
			throw new BusinessRuleException(ErrorCode.DATE_OUT_OF_RANGE);
		}

		Pitch pitch = pitchRepository.findById(pitchId).orElseThrow();
		PitchHours hours = hoursOf(pitchId);
		Instant dayStart = TurkeyTime.at(date, 0);
		Instant dayEnd = TurkeyTime.at(date.plusDays(1), 0);

		Map<Instant, CalendarSlotResponse> slots = new TreeMap<>();
		for (OpenSlot slot : hours.slots(date)) {
			BigDecimal price = SlotPrices.of(pitch, slot).orElse(null);
			slots.put(slot.startsAt(), CalendarSlotResponse.free(slot.startsAt(), hasStarted(slot.startsAt(), now), price));
		}
		for (SlotClosure closure : slotClosureRepository.findBetween(pitchId, dayStart, dayEnd)) {
			// Çalışma saatlerinin dışında kalan kapalı saat gösterilmez
			slots.replace(closure.getStartsAt(),
					CalendarSlotResponse.closed(closure, hasStarted(closure.getStartsAt(), now)));
		}
		for (Booking booking : bookingRepository.findActiveBetween(pitchId, dayStart, dayEnd, now)) {
			slots.put(booking.getStartsAt(),
					CalendarSlotResponse.booked(booking, hasStarted(booking.getStartsAt(), now)));
		}
		return new CalendarDayResponse(date, today, pitch.isPublished(), !hours.isEmpty(),
				List.copyOf(slots.values()));
	}

	// Kapatma ve açma

	@Override
	@Transactional
	public void close(CurrentUser currentUser, Long pitchId, ClosureRequest request) {
		businessAccessService.requirePitch(currentUser, pitchId);
		pitchScheduleService.lock(pitchId);
		PitchHours hours = hoursOf(pitchId);
		List<Instant> startTimes = new ArrayList<>();
		for (int i = 0; i < request.hourCount(); i++) {
			Instant startsAt = request.startsAt().plus(Duration.ofHours(i));
			startTimes.add(slotService.requireSelectable(hours, startsAt).startsAt());
		}
		requireNoBooking(pitchId, startTimes);
		saveClosures(currentUser, pitchId, startTimes);
	}

	@Override
	@Transactional
	public void reopen(CurrentUser currentUser, Long pitchId, Long closureId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		pitchScheduleService.lock(pitchId);
		SlotClosure closure = slotClosureRepository.findByIdAndPitchId(closureId, pitchId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (hasStarted(closure.getStartsAt(), clock.instant())) {
			throw new ConflictException(ErrorCode.SLOT_NOT_BOOKABLE);
		}
		slotClosureRepository.delete(closure);
	}

	private void requireNoBooking(Long pitchId, List<Instant> startTimes) {
		List<BookingConflictResponse> conflicts = pitchScheduleService.upcoming(pitchId).stream()
				.filter(booking -> startTimes.contains(booking.startsAt()))
				.toList();
		if (!conflicts.isEmpty()) {
			throw new ConflictException(ErrorCode.PITCH_HAS_BOOKINGS).with("conflicts", conflicts);
		}
	}

	/** Zaten kapalı olan saatin satırı ve kapatanı değişmez. */
	private void saveClosures(CurrentUser currentUser, Long pitchId, List<Instant> startTimes) {
		Set<Instant> closedTimes = new HashSet<>();
		Instant end = startTimes.getLast().plus(Duration.ofHours(1));
		for (SlotClosure closure : slotClosureRepository.findBetween(pitchId, startTimes.getFirst(), end)) {
			closedTimes.add(closure.getStartsAt());
		}
		User user = userRepository.findById(currentUser.userId()).orElseThrow();
		for (Instant startsAt : startTimes) {
			if (!closedTimes.contains(startsAt)) {
				SlotClosure closure = new SlotClosure();
				closure.setPitch(pitchRepository.getReferenceById(pitchId));
				closure.setStartsAt(startsAt);
				closure.setClosedByUser(user);
				closure.setClosedByName(user.getFullName());
				slotClosureRepository.save(closure);
			}
		}
	}

	// Telefon rezervasyonu

	/** Saha kilitten sonra okunur; o sırada yayından kalktıysa veya fiyatı değiştiyse yeni hâli görülür. */
	@Override
	@Transactional
	public PhoneBookingResponse addPhoneBooking(CurrentUser currentUser, Long pitchId, PhoneBookingRequest request) {
		businessAccessService.requirePitch(currentUser, pitchId);
		OpenSlot slot = slotService.lockBookable(pitchId, request.startsAt());
		Pitch pitch = pitchRepository.findById(pitchId).orElseThrow();
		if (!pitch.isPublished()) {
			throw new BusinessRuleException(ErrorCode.PITCH_NOT_PUBLISHED);
		}
		BigDecimal price = SlotPrices.of(pitch, slot)
				.orElseThrow(() -> new BusinessRuleException(ErrorCode.PRICES_MISSING));
		User user = userRepository.findById(currentUser.userId()).orElseThrow();

		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setSource(BookingSource.PHONE);
		booking.setStatus(BookingStatus.CONFIRMED);
		booking.setStartsAt(slot.startsAt());
		booking.setPrice(price);
		booking.setCustomerName(request.customerName());
		booking.setCustomerPhone(request.customerPhone());
		booking.setCreatedByUser(user);
		booking.setCreatedByName(user.getFullName());
		return new PhoneBookingResponse(bookingRepository.save(booking).getId());
	}

	// Yardımcılar

	private PitchHours hoursOf(Long pitchId) {
		return pitchHoursService.load(List.of(pitchId)).get(pitchId);
	}

	private boolean hasStarted(Instant startsAt, Instant now) {
		return !startsAt.isAfter(now);
	}

}
