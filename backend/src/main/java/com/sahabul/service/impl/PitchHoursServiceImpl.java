package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.hours.WorkingDay;
import com.sahabul.dto.hours.WorkingHoursChange;
import com.sahabul.dto.hours.WorkingHoursRequest;
import com.sahabul.dto.hours.WorkingHoursResponse;
import com.sahabul.dto.pitch.BookingConflictResponse;
import com.sahabul.entity.PitchWorkingHour;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.PitchWorkingHourRepository;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.service.schedule.PitchHours.Row;
import com.sahabul.util.TurkeyTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PitchHoursServiceImpl implements IPitchHoursService {

	private final IBusinessAccessService businessAccessService;

	private final IPitchScheduleService pitchScheduleService;

	private final PitchRepository pitchRepository;

	private final PitchWorkingHourRepository pitchWorkingHourRepository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public WorkingHoursResponse get(CurrentUser currentUser, Long pitchId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		return toResponse(findRows(pitchId));
	}

	@Override
	@Transactional
	public WorkingHoursResponse save(CurrentUser currentUser, Long pitchId, WorkingHoursRequest request) {
		businessAccessService.requirePitch(currentUser, pitchId);
		LocalDate startDate = startDate(request);
		List<Row> newWeek = request.days().stream()
				.map(day -> new Row(day.dayOfWeek(), day.openHour(), day.closeHour(), startDate))
				.toList();
		requireNoOverlap(newWeek);

		// Saatler kilitten sonra okunur; aynı anda kaydedilen başka saatler de görülür
		pitchScheduleService.lock(pitchId);
		PitchHours newHours = new PitchHours(findRows(pitchId)).with(newWeek);
		requireNoConflict(pitchId, startDate, newHours);
		saveWeek(pitchId, startDate, newWeek);
		return toResponse(findRows(pitchId));
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, PitchHours> load(Collection<Long> pitchIds) {
		Map<Long, List<Row>> rows = new HashMap<>();
		for (Long pitchId : pitchIds) {
			rows.put(pitchId, new ArrayList<>());
		}
		for (PitchWorkingHour hour : pitchWorkingHourRepository.findByPitchIdIn(pitchIds)) {
			rows.get(hour.getPitch().getId()).add(toRow(hour));
		}

		Map<Long, PitchHours> hours = new HashMap<>();
		rows.forEach((pitchId, pitchRows) -> hours.put(pitchId, new PitchHours(pitchRows)));
		return hours;
	}

	// Kaydetmeden önceki kontroller

	private LocalDate startDate(WorkingHoursRequest request) {
		LocalDate today = today();
		if (request.validFrom() == null) {
			return today;
		}
		if (request.validFrom().isBefore(today)) {
			throw new BusinessRuleException(ErrorCode.START_DATE_PAST)
					.withField("validFrom", "Bugün veya sonraki bir gün seç.");
		}
		return request.validFrom();
	}

	private void requireNoOverlap(List<Row> week) {
		OptionalInt overlappingDay = PitchHours.overlap(week);
		if (overlappingDay.isPresent()) {
			throw new BusinessRuleException(ErrorCode.HOURS_OVERLAP).with("dayOfWeek", overlappingDay.getAsInt());
		}
	}

	/** Başlangıç tarihinden önceki rezervasyonlara bakılmaz; onların saatleri değişmez. */
	private void requireNoConflict(Long pitchId, LocalDate startDate, PitchHours newHours) {
		List<BookingConflictResponse> conflicts = pitchScheduleService.upcoming(pitchId).stream()
				.filter(booking -> !TurkeyTime.dateOf(booking.startsAt()).isBefore(startDate))
				.filter(booking -> newHours.slotAt(booking.startsAt()).isEmpty())
				.toList();
		if (!conflicts.isEmpty()) {
			throw new ConflictException(ErrorCode.PITCH_HAS_BOOKINGS).with("conflicts", conflicts);
		}
	}

	// Kaydetme

	/** Aynı tarihte başlayan satırlar güncellenir, yoksa yenileri eklenir. */
	private void saveWeek(Long pitchId, LocalDate startDate, List<Row> week) {
		Map<Integer, PitchWorkingHour> savedDays = new HashMap<>();
		for (PitchWorkingHour hour : pitchWorkingHourRepository.findByPitchIdAndValidFrom(pitchId, startDate)) {
			savedDays.put(hour.getDayOfWeek(), hour);
		}
		for (Row row : week) {
			PitchWorkingHour hour = savedDays.getOrDefault(row.dayOfWeek(), new PitchWorkingHour());
			hour.setPitch(pitchRepository.getReferenceById(pitchId));
			hour.setDayOfWeek(row.dayOfWeek());
			hour.setOpenHour(row.openHour());
			hour.setCloseHour(row.closeHour());
			hour.setValidFrom(startDate);
			pitchWorkingHourRepository.save(hour);
		}
	}

	// Yardımcılar

	private LocalDate today() {
		return TurkeyTime.dateOf(clock.instant());
	}

	/** Başlangıç tarihi ve gün sırasıyla. */
	private List<Row> findRows(Long pitchId) {
		return pitchWorkingHourRepository.findByPitchIdOrderByValidFromAscDayOfWeekAsc(pitchId).stream()
				.map(this::toRow)
				.toList();
	}

	private Row toRow(PitchWorkingHour hour) {
		return new Row(hour.getDayOfWeek(), hour.getOpenHour(), hour.getCloseHour(), hour.getValidFrom());
	}

	private WorkingHoursResponse toResponse(List<Row> rows) {
		LocalDate today = today();
		List<WorkingDay> current = new PitchHours(rows).week(today).stream().map(this::toDay).toList();

		Map<LocalDate, List<WorkingDay>> futureWeeks = new TreeMap<>();
		for (Row row : rows) {
			if (row.validFrom().isAfter(today)) {
				futureWeeks.computeIfAbsent(row.validFrom(), date -> new ArrayList<>()).add(toDay(row));
			}
		}
		List<WorkingHoursChange> upcoming = futureWeeks.entrySet().stream()
				.map(week -> new WorkingHoursChange(week.getKey(), week.getValue()))
				.toList();
		return new WorkingHoursResponse(current.isEmpty() ? null : current, upcoming);
	}

	private WorkingDay toDay(Row row) {
		return new WorkingDay(row.dayOfWeek(), row.openHour(), row.closeHour());
	}

}
