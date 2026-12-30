package com.sahabul.service.schedule;

import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * Bir sahanın geçmiş, bugünkü ve ileri tarihli bütün çalışma saatleri. Bir günün açık saatlerini hesaplar;
 * veritabanına erişmez (FR-16, FR-18).
 */
public final class PitchHours {

	private static final int DAYS_IN_WEEK = 7;

	private static final int MIDNIGHT = 24;

	/** Haftanın bir gününün, verilen tarihten başlayarak geçerli saatleri. Kapalı günde iki saat de null'dır. */
	public record Row(int dayOfWeek, Integer openHour, Integer closeHour, LocalDate validFrom) {

		boolean isOpen() {
			return openHour != null;
		}

		/** Ertesi gün kapanır; gece yarısı kapanan ve 24 saat açık olan gün de böyledir. */
		boolean closesNextDay() {
			return closeHour <= openHour;
		}

	}

	private final List<Row> rows;

	/** Haftanın her gününün satırları, başlangıç tarihine göre sıralı. */
	private final Map<Integer, TreeMap<LocalDate, Row>> rowsByDay = new HashMap<>();

	/** Aynı güne ait, aynı tarihte başlayan iki satırdan sonraki geçerlidir. */
	public PitchHours(Collection<Row> rows) {
		this.rows = List.copyOf(rows);
		for (Row row : rows) {
			rowsByDay.computeIfAbsent(row.dayOfWeek(), day -> new TreeMap<>()).put(row.validFrom(), row);
		}
	}

	/** Değişiklik eklenmiş yeni saatler; kaydetmeden önce sonucunu görmek için. */
	public PitchHours with(Collection<Row> changes) {
		List<Row> allRows = new ArrayList<>(rows);
		allRows.addAll(changes);
		return new PitchHours(allRows);
	}

	/** Sahaya hiç çalışma saati girilmemiş. */
	public boolean isEmpty() {
		return rows.isEmpty();
	}

	/** Sahanın çalışma saatlerinin başladığı ilk gün; hiç saat girilmemişse boş. */
	public Optional<LocalDate> firstDay() {
		return rows.stream().map(Row::validFrom).min(Comparator.naturalOrder());
	}

	/** Verilen tarihte geçerli hafta, pazartesiden pazara. O tarihte geçerli saat yoksa boş liste. */
	public List<Row> week(LocalDate date) {
		List<Row> week = new ArrayList<>();
		for (int day = 1; day <= DAYS_IN_WEEK; day++) {
			validRow(day, date).ifPresent(week::add);
		}
		return week;
	}

	/** O takvim gününde başlayan açık saatler, sırayla. */
	public List<OpenSlot> slots(LocalDate date) {
		Optional<Row> today = openRow(date);
		Optional<Row> yesterday = openRow(date.minusDays(1));
		int openHour = today.map(Row::openHour).orElse(MIDNIGHT);
		int nightEnd = yesterday.filter(Row::closesNextDay).map(Row::closeHour).orElse(0);

		List<OpenSlot> slots = new ArrayList<>();
		// Önceki günden taşan saatler, bu günün açılışı daha erkense orada biter
		for (int hour = 0; hour < Math.min(nightEnd, openHour); hour++) {
			slots.add(new OpenSlot(TurkeyTime.at(date, hour), hour, date, date.minusDays(1)));
		}
		if (today.isPresent()) {
			int closeHour = today.get().closesNextDay() ? MIDNIGHT : today.get().closeHour();
			for (int hour = openHour; hour < closeHour; hour++) {
				slots.add(new OpenSlot(TurkeyTime.at(date, hour), hour, date, date));
			}
		}
		return slots;
	}

	/** O anda başlayan açık saat; saha kapalıysa veya an tam saat değilse boş. */
	public Optional<OpenSlot> slotAt(Instant startsAt) {
		return slots(TurkeyTime.dateOf(startsAt)).stream()
				.filter(slot -> slot.startsAt().equals(startsAt))
				.findFirst();
	}

	/**
	 * Kapanışı ertesi günün açılışını geçen ilk gün. {@code week} yedi günün tamamıdır; pazarın ertesi günü
	 * pazartesidir.
	 */
	public static OptionalInt overlap(Collection<Row> week) {
		Map<Integer, Row> days = new HashMap<>();
		week.forEach(row -> days.put(row.dayOfWeek(), row));
		for (int day = 1; day <= DAYS_IN_WEEK; day++) {
			Row today = days.get(day);
			Row tomorrow = days.get(day % DAYS_IN_WEEK + 1);
			if (today.isOpen() && tomorrow.isOpen() && today.closesNextDay()
					&& today.closeHour() > tomorrow.openHour()) {
				return OptionalInt.of(day);
			}
		}
		return OptionalInt.empty();
	}

	private Optional<Row> openRow(LocalDate date) {
		return validRow(date.getDayOfWeek().getValue(), date).filter(Row::isOpen);
	}

	/** Haftanın gününe ait, verilen tarihe kadar başlamış en yeni satır. */
	private Optional<Row> validRow(int dayOfWeek, LocalDate date) {
		TreeMap<LocalDate, Row> dayRows = rowsByDay.get(dayOfWeek);
		return dayRows == null ? Optional.empty() : Optional.ofNullable(dayRows.floorEntry(date)).map(Map.Entry::getValue);
	}

}
