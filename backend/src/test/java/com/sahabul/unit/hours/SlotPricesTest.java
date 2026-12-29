package com.sahabul.unit.hours;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Pitch;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.service.schedule.PitchHours.Row;
import com.sahabul.service.schedule.SlotPrices;
import com.sahabul.util.TurkeyTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Saha her gün 10:00-02:00 açıktır, akşam 18:00'de başlar. 5 Mart 2027 cumadır. */
class SlotPricesTest {

	private static final LocalDate FRIDAY = LocalDate.of(2027, 3, 5);

	private Pitch pitch;

	@BeforeEach
	void createPitch() {
		pitch = new Pitch();
		pitch.setWeekdayDayPrice(new BigDecimal("900"));
		pitch.setWeekdayEveningPrice(new BigDecimal("1500"));
		pitch.setWeekendDayPrice(new BigDecimal("1200"));
		pitch.setWeekendEveningPrice(new BigDecimal("1800"));
		pitch.setEveningStartHour(18);
	}

	@ParameterizedTest(name = "{0} saat {1}: {2} TL")
	@CsvSource({
			"2027-03-05, 17, 900",
			"2027-03-05, 18, 1500",
			"2027-03-06, 0, 1500",
			"2027-03-06, 1, 1500",
			"2027-03-06, 10, 1200",
			"2027-03-06, 18, 1800",
			"2027-03-07, 1, 1800",
			"2027-03-07, 17, 1200",
			"2027-03-08, 0, 1800",
			"2027-03-08, 10, 900"})
	@DisplayName("Fiyat, saatin bağlı olduğu çalışma gününe ve akşamın başlangıcına göredir (FR-17, FR-18)")
	void findsPrice(LocalDate date, int hour, BigDecimal price) {
		assertThat(SlotPrices.of(pitch, slot(10, 2, date, hour))).contains(price);
	}

	@Test
	@DisplayName("Açılışı 00:00 olan günde 00:00 gündüz fiyatıyla satılır (FR-18)")
	void usesDayPriceAtOwnMidnight() {
		assertThat(SlotPrices.of(pitch, slot(0, 0, FRIDAY, 0))).contains(new BigDecimal("900"));
	}

	@Test
	@DisplayName("Fiyatlardan biri veya akşamın başlangıcı eksikse hiçbir saatin fiyatı yoktur (FR-17)")
	void needsEveryPrice() {
		assertMissingWithout(pitch -> pitch.setWeekdayDayPrice(null));
		assertMissingWithout(pitch -> pitch.setWeekdayEveningPrice(null));
		assertMissingWithout(pitch -> pitch.setWeekendDayPrice(null));
		assertMissingWithout(pitch -> pitch.setWeekendEveningPrice(null));
		assertMissingWithout(pitch -> pitch.setEveningStartHour(null));
	}

	@Test
	@DisplayName("Dört fiyat ve akşamın başlangıcı doluysa eksik yoktur (FR-17)")
	void acceptsCompletePrices() {
		assertThat(SlotPrices.missing(pitch)).isFalse();
	}

	// Yardımcılar

	private void assertMissingWithout(Consumer<Pitch> removal) {
		createPitch();
		removal.accept(pitch);

		assertThat(SlotPrices.missing(pitch)).isTrue();
		assertThat(SlotPrices.of(pitch, slot(10, 2, FRIDAY, 17))).isEmpty();
	}

	/** Her gün verilen saatlerde açık bir sahanın, verilen gündeki saati. */
	private OpenSlot slot(int openHour, int closeHour, LocalDate date, int hour) {
		List<Row> week = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			week.add(new Row(day, openHour, closeHour, LocalDate.of(2027, 1, 1)));
		}
		return new PitchHours(week).slotAt(TurkeyTime.at(date, hour)).orElseThrow();
	}

}
