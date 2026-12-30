package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.calendar.CalendarPitchResponse;
import com.sahabul.dto.report.ReportQuery;
import com.sahabul.dto.report.ReportResponse;
import com.sahabul.enums.BookingSource;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.BookingRepository.PlayedMatch;
import com.sahabul.repository.PaymentRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.repository.SlotClosureRepository.ClosedSlot;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.interfaces.IReportService;
import com.sahabul.service.schedule.Occupancy;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.util.TurkeyTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportServiceImpl implements IReportService {

	private final IBusinessAccessService businessAccessService;

	private final IPitchHoursService pitchHoursService;

	private final PitchRepository pitchRepository;

	private final BookingRepository bookingRepository;

	private final SlotClosureRepository slotClosureRepository;

	private final PaymentRepository paymentRepository;

	private final Clock clock;

	/** İki gün de dahildir. */
	private record DayRange(LocalDate first, LocalDate last) {
	}

	@Override
	public ReportResponse report(CurrentUser currentUser, ReportQuery query) {
		List<CalendarPitchResponse> pitches = pitchRepository
				.findByBusinessIdOrderById(businessAccessService.businessId(currentUser)).stream()
				.map(pitch -> new CalendarPitchResponse(pitch.getId(), pitch.getName()))
				.toList();
		List<Long> pitchIds = pitches.stream().map(CalendarPitchResponse::id).toList();
		if (query.pitchId() != null) {
			businessAccessService.requirePitch(currentUser, query.pitchId());
			pitchIds = List.of(query.pitchId());
		}

		Instant now = clock.instant();
		Map<Long, PitchHours> hours = pitchHoursService.load(pitchIds);
		Optional<DayRange> range = shorten(query, hours.values(), TurkeyTime.dateOf(now));
		if (range.isEmpty()) {
			return toResponse(pitches, new Occupancy(), 0, List.of(), BigDecimal.ZERO);
		}

		Instant start = TurkeyTime.at(range.get().first(), 0);
		Instant end = TurkeyTime.at(range.get().last().plusDays(1), 0);
		List<PlayedMatch> matches = bookingRepository.findPlayed(pitchIds, start, end, now);
		Map<Long, Set<Instant>> bookedTimes = new HashMap<>();
		Map<Long, Set<Instant>> closedTimes = new HashMap<>();
		for (Long pitchId : pitchIds) {
			bookedTimes.put(pitchId, new HashSet<>());
			closedTimes.put(pitchId, new HashSet<>());
		}
		for (PlayedMatch match : matches) {
			bookedTimes.get(match.getPitchId()).add(match.getStartsAt());
		}
		for (ClosedSlot closed : slotClosureRepository.findClosed(pitchIds, start, end)) {
			closedTimes.get(closed.getPitchId()).add(closed.getStartsAt());
		}

		Occupancy occupancy = new Occupancy();
		int closedHours = 0;
		for (Long pitchId : pitchIds) {
			closedHours += count(occupancy, hours.get(pitchId), range.get(), bookedTimes.get(pitchId),
					closedTimes.get(pitchId), now);
		}
		return toResponse(pitches, occupancy, closedHours, matches,
				paymentRepository.sumNetAmount(pitchIds, start, end, now));
	}

	/**
	 * Aralığı, hesaplanacak saati olan günlere indirir: sahaların ilk çalışma gününden bugüne kadar. Çok geniş aralık
	 * da böylece hızlı hesaplanır. Geriye gün kalmazsa boştur.
	 */
	private Optional<DayRange> shorten(ReportQuery query, Collection<PitchHours> hours, LocalDate today) {
		LocalDate last = query.to().isAfter(today) ? today : query.to();
		return hours.stream()
				.flatMap(pitchHours -> pitchHours.firstDay().stream())
				.min(Comparator.naturalOrder())
				.map(firstDay -> firstDay.isAfter(query.from()) ? firstDay : query.from())
				.filter(first -> !first.isAfter(last))
				.map(first -> new DayRange(first, last));
	}

	/** Bir sahanın başlamış saatlerini sayar; kapatılmış saatlerin sayısını döndürür. */
	private int count(Occupancy occupancy, PitchHours hours, DayRange range, Set<Instant> bookedTimes,
			Set<Instant> closedTimes, Instant now) {
		int closedHours = 0;
		// Sayılan rezervasyon buradan çıkarılır
		Set<Instant> remainingBookings = new HashSet<>(bookedTimes);
		for (LocalDate day = range.first(); !day.isAfter(range.last()); day = day.plusDays(1)) {
			for (OpenSlot slot : hours.slots(day)) {
				if (slot.startsAt().isAfter(now)) {
					break;
				}
				boolean booked = remainingBookings.remove(slot.startsAt());
				if (!booked && closedTimes.contains(slot.startsAt())) {
					closedHours++;
				} else {
					occupancy.add(slot.date().getDayOfWeek(), slot.hour(), booked);
				}
			}
		}
		// Çalışma saatleri sonradan değiştiği için saatlerin dışında kalan rezervasyon da açık ve dolu saattir
		for (Instant startsAt : remainingBookings) {
			occupancy.add(TurkeyTime.dateOf(startsAt).getDayOfWeek(), TurkeyTime.hourOf(startsAt), true);
		}
		return closedHours;
	}

	private ReportResponse toResponse(List<CalendarPitchResponse> pitches, Occupancy occupancy, int closedHours,
			List<PlayedMatch> matches, BigDecimal appIncome) {
		int phoneBookings = 0;
		BigDecimal phoneIncome = BigDecimal.ZERO;
		for (PlayedMatch match : matches) {
			if (match.getSource() == BookingSource.PHONE) {
				phoneBookings++;
				phoneIncome = phoneIncome.add(match.getPrice());
			}
		}
		return new ReportResponse(pitches, occupancy.openTotal(), occupancy.bookedTotal(), closedHours,
				occupancy.percent(), matches.size() - phoneBookings, appIncome, phoneBookings, phoneIncome,
				appIncome.add(phoneIncome), occupancy.rows());
	}

}
