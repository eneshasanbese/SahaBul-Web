package com.sahabul.unit.hours;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.service.schedule.PitchHours.Row;
import com.sahabul.util.TurkeyTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Saatler 0-23 arasındadır; "16-2", 16:00'dan ertesi gün 02:00'ye kadar demektir. */
class PitchHoursTest {

	private static final LocalDate FIRST_DAY = LocalDate.of(2027, 1, 1);

	private static final LocalDate MONDAY = LocalDate.of(2027, 3, 1);

	private static final LocalDate TUESDAY = MONDAY.plusDays(1);

	private static final LocalDate SUNDAY = MONDAY.minusDays(1);

	// Bir günün saatleri

	@Test
	@DisplayName("16-2 açık sahada bir günün saatleri 0, 1 ve 16-23'tür (FR-16, FR-18)")
	void addsHoursAfterMidnight() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).containsExactly(0, 1, 16, 17, 18, 19, 20, 21, 22, 23);
	}

	@Test
	@DisplayName("Saatlerin geçerli olduğu ilk günde önceki günden taşan saat yoktur (FR-16)")
	void startsOnFirstDay() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		assertThat(hoursOf(hours, FIRST_DAY)).containsExactly(16, 17, 18, 19, 20, 21, 22, 23);
		assertThat(hoursOf(hours, FIRST_DAY.minusDays(1))).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({"0, 0", "6, 6"})
	@DisplayName("Açılış ve kapanış aynıysa saha 24 saat açıktır (FR-16)")
	void opensAllDay(int openHour, int closeHour) {
		PitchHours hours = new PitchHours(everyDay(openHour, closeHour, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(0, 24));
	}

	@Test
	@DisplayName("Gece yarısı kapanan sahanın son saati 23'tür (FR-16)")
	void closesAtMidnight() {
		PitchHours hours = new PitchHours(everyDay(10, 0, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(10, 24));
	}

	@Test
	@DisplayName("Aynı gün kapanan saha kapanış saatinden önce biter (FR-16)")
	void closesOnSameDay() {
		PitchHours hours = new PitchHours(everyDay(10, 20, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(10, 20));
	}

	@Test
	@DisplayName("Kapalı günde yalnız önceki günden taşan saatler açıktır (FR-16)")
	void closesWholeDay() {
		List<Row> week = everyDay(16, 2, FIRST_DAY);
		week.set(0, new Row(1, null, null, FIRST_DAY));
		PitchHours hours = new PitchHours(week);

		assertThat(hoursOf(hours, MONDAY)).containsExactly(0, 1);
		assertThat(hoursOf(hours, TUESDAY)).isEqualTo(hoursBetween(16, 24));
	}

	@Test
	@DisplayName("Saati girilmemiş saha her gün kapalıdır (FR-16)")
	void closesWithoutHours() {
		PitchHours hours = new PitchHours(List.of());

		assertThat(hours.isEmpty()).isTrue();
		assertThat(hoursOf(hours, MONDAY)).isEmpty();
		assertThat(hours.week(MONDAY)).isEmpty();
	}

	@Test
	@DisplayName("Gece yarısından sonraki saat, önceki çalışma gününe bağlıdır (FR-18)")
	void linksNightToPreviousDay() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		List<OpenSlot> slots = hours.slots(MONDAY);

		assertThat(slots.get(1)).isEqualTo(new OpenSlot(TurkeyTime.at(MONDAY, 1), 1, MONDAY, SUNDAY));
		assertThat(slots.get(2)).isEqualTo(new OpenSlot(TurkeyTime.at(MONDAY, 16), 16, MONDAY, MONDAY));
	}

	@Test
	@DisplayName("İlk gün, en eski çalışma saatinin başladığı gündür; saat girilmemişse yoktur (FR-59)")
	void findsFirstDay() {
		PitchHours hours = new PitchHours(everyDay(16, 2, MONDAY)).with(everyDay(10, 20, FIRST_DAY));

		assertThat(hours.firstDay()).contains(FIRST_DAY);
		assertThat(new PitchHours(List.of()).firstDay()).isEmpty();
	}

	// Saatlerin değişmesi

	@Test
	@DisplayName("24 saate geçilen gün 00:00'dan başlayarak yeni saatlere aittir (FR-16)")
	void newHoursCutOldNight() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY)).with(everyDay(0, 0, MONDAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(0, 24));
		assertThat(hours.slots(MONDAY)).extracting(OpenSlot::workingDay).containsOnly(MONDAY);
	}

	@Test
	@DisplayName("Eski gece saatleri, yeni günün açılışında biter (FR-16)")
	void oldNightEndsAtNewOpening() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY)).with(everyDay(1, 20, MONDAY));

		List<OpenSlot> slots = hours.slots(MONDAY);

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(0, 20));
		assertThat(slots.get(0).workingDay()).isEqualTo(SUNDAY);
		assertThat(slots.get(1).workingDay()).isEqualTo(MONDAY);
	}

	@Test
	@DisplayName("Değişiklik önceki günlerin saatlerini değiştirmez (FR-16)")
	void keepsPastHours() {
		PitchHours oldHours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		PitchHours newHours = oldHours.with(everyDay(10, 20, MONDAY));

		assertThat(newHours.slots(SUNDAY)).isEqualTo(oldHours.slots(SUNDAY));
		assertThat(hoursOf(newHours, TUESDAY)).isEqualTo(hoursBetween(10, 20));
	}

	@Test
	@DisplayName("Değişikliği denemek eldeki saatleri değiştirmez (FR-16)")
	void triesChangeOnCopy() {
		PitchHours hours = new PitchHours(everyDay(10, 0, FIRST_DAY));

		hours.with(everyDay(16, 20, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(10, 24));
	}

	@Test
	@DisplayName("Aynı tarihten başlayan yeni saatler eskisinin yerine geçer (FR-16)")
	void replacesSameStartDate() {
		PitchHours hours = new PitchHours(everyDay(10, 0, FIRST_DAY)).with(everyDay(16, 20, FIRST_DAY));

		assertThat(hoursOf(hours, MONDAY)).isEqualTo(hoursBetween(16, 20));
	}

	@Test
	@DisplayName("Bir tarihte, o tarihe kadar başlamış saatlerin en yenisi geçerlidir (FR-16)")
	void findsWeekOfDate() {
		List<Row> oldWeek = everyDay(10, 0, FIRST_DAY);
		List<Row> newWeek = everyDay(16, 2, MONDAY);
		PitchHours hours = new PitchHours(newWeek).with(oldWeek);

		assertThat(hours.week(FIRST_DAY.minusDays(1))).isEmpty();
		assertThat(hours.week(SUNDAY)).isEqualTo(oldWeek);
		assertThat(hours.week(MONDAY)).isEqualTo(newWeek);
	}

	// Tek bir saat

	@Test
	@DisplayName("Açık bir saatin başlangıcı verilince o saat bulunur (FR-25)")
	void findsOpenSlot() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		assertThat(hours.slotAt(TurkeyTime.at(MONDAY, 1)))
				.contains(new OpenSlot(TurkeyTime.at(MONDAY, 1), 1, MONDAY, SUNDAY));
	}

	@Test
	@DisplayName("Kapalı saatte ve saat başı olmayan anda açık saat yoktur (FR-25)")
	void rejectsClosedSlot() {
		PitchHours hours = new PitchHours(everyDay(16, 2, FIRST_DAY));

		assertThat(hours.slotAt(TurkeyTime.at(MONDAY, 2))).isEmpty();
		assertThat(hours.slotAt(TurkeyTime.at(MONDAY, 15))).isEmpty();
		assertThat(hours.slotAt(TurkeyTime.at(MONDAY, 16).plusSeconds(1800))).isEmpty();
	}

	// Kapanışı ertesi günün açılışını geçen gün

	@Test
	@DisplayName("Cuma 11'de kapanıp cumartesi 10'da açılan haftada cuma çakışır (FR-16)")
	void findsOverlap() {
		List<Row> week = everyDay(16, 2, FIRST_DAY);
		week.set(4, new Row(5, 16, 11, FIRST_DAY));
		week.set(5, new Row(6, 10, 2, FIRST_DAY));

		assertThat(PitchHours.overlap(week)).hasValue(5);
	}

	@Test
	@DisplayName("Pazarın kapanışı pazartesinin açılışıyla karşılaştırılır (FR-16)")
	void comparesSundayWithMonday() {
		List<Row> week = everyDay(16, 2, FIRST_DAY);
		week.set(0, new Row(1, 1, 20, FIRST_DAY));

		assertThat(PitchHours.overlap(week)).hasValue(7);
	}

	@Test
	@DisplayName("Birden çok gün çakışırsa haftanın ilki bulunur (FR-16)")
	void findsFirstOverlap() {
		List<Row> week = everyDay(16, 2, FIRST_DAY);
		week.set(2, new Row(3, 1, 20, FIRST_DAY));
		week.set(5, new Row(6, 1, 20, FIRST_DAY));

		assertThat(PitchHours.overlap(week)).hasValue(2);
	}

	@Test
	@DisplayName("24 saat açık gün, ertesi gün daha erken açılıyorsa çakışır (FR-16)")
	void findsOverlapOfAllDay() {
		List<Row> week = everyDay(6, 6, FIRST_DAY);
		week.set(2, new Row(3, 5, 5, FIRST_DAY));

		assertThat(PitchHours.overlap(week)).hasValue(2);
	}

	@Test
	@DisplayName("Kapanış ertesi günün açılışına eşitse veya ertesi gün kapalıysa çakışma yoktur (FR-16)")
	void allowsTouchingDays() {
		List<Row> week = everyDay(10, 10, FIRST_DAY);
		week.set(3, new Row(4, null, null, FIRST_DAY));

		assertThat(PitchHours.overlap(week)).isEmpty();
	}

	/**
	 * Haftanın 168 saati tek tek sayılır: her çalışma günü açılıştan başlayıp kapanışa kadar kendi saatlerini
	 * işaretler. Aynı saati iki gün işaretlerse hafta çakışıyordur; işaretlemezse sonuç PitchHours ile aynı çıkmalıdır.
	 */
	@Test
	@DisplayName("Rastgele haftalarda saat saat sayılan sonuç aynı çıkar (FR-16, FR-18)")
	void matchesHourByHourCount() {
		Random random = new Random(7);
		int validWeekCount = 0;
		for (int i = 0; i < 20_000; i++) {
			List<Row> week = randomWeek(random);
			Integer[] ownerDays = new Integer[7 * 24];
			boolean overlaps = false;
			for (Row row : week) {
				for (int hour : openHoursOfWeek(row)) {
					overlaps = overlaps || ownerDays[hour] != null;
					ownerDays[hour] = row.dayOfWeek();
				}
			}

			assertThat(PitchHours.overlap(week).isPresent()).as("%s", week).isEqualTo(overlaps);
			if (!overlaps) {
				validWeekCount++;
				assertThat(ownerDaysOf(new PitchHours(week))).as("%s", week).isEqualTo(ownerDays);
			}
		}
		// Karşılaştırma gerçekten yapılmış olsun
		assertThat(validWeekCount).isGreaterThan(1000);
	}

	// Yardımcılar

	private List<Row> everyDay(int openHour, int closeHour, LocalDate validFrom) {
		List<Row> week = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			week.add(new Row(day, openHour, closeHour, validFrom));
		}
		return week;
	}

	private List<Integer> hoursOf(PitchHours hours, LocalDate date) {
		return hours.slots(date).stream().map(OpenSlot::hour).toList();
	}

	private List<Integer> hoursBetween(int start, int end) {
		return IntStream.range(start, end).boxed().toList();
	}

	/** Günlerin beşte biri kapalıdır; dörtte biri gece yarısı kapanır ki çakışmayan hafta da çıksın. */
	private List<Row> randomWeek(Random random) {
		List<Row> week = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			boolean closed = random.nextInt(5) == 0;
			int closeHour = random.nextInt(4) == 0 ? 0 : random.nextInt(24);
			week.add(closed ? new Row(day, null, null, FIRST_DAY)
					: new Row(day, random.nextInt(24), closeHour, FIRST_DAY));
		}
		return week;
	}

	/** Günün açık olduğu saatler; pazartesi 00:00 sıfırdır, pazar gecesi haftanın başına döner. */
	private List<Integer> openHoursOfWeek(Row row) {
		List<Integer> hours = new ArrayList<>();
		if (row.openHour() == null) {
			return hours;
		}
		int start = (row.dayOfWeek() - 1) * 24 + row.openHour();
		int length = row.closeHour() > row.openHour()
				? row.closeHour() - row.openHour()
				: 24 - row.openHour() + row.closeHour();
		for (int i = 0; i < length; i++) {
			hours.add((start + i) % (7 * 24));
		}
		return hours;
	}

	/** Haftanın her saati için, PitchHours'a göre bağlı olduğu çalışma günü; kapalı saatte null. */
	private Integer[] ownerDaysOf(PitchHours hours) {
		Integer[] ownerDays = new Integer[7 * 24];
		for (int day = 0; day < 7; day++) {
			for (OpenSlot slot : hours.slots(MONDAY.plusDays(day))) {
				ownerDays[day * 24 + slot.hour()] = slot.workingDay().getDayOfWeek().getValue();
			}
		}
		return ownerDays;
	}

}
