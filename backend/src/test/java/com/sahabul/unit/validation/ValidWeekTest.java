package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.dto.hours.WorkingDay;
import com.sahabul.validation.ValidWeek;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ValidWeekTest {

	private static final String MISSING_DAY = "Bütün günlerin saatini gir veya günü kapalı işaretle.";

	private static final String MISSING_HOUR = "Açılış ve kapanış saatini seç.";

	record WeekForm(@ValidWeek List<WorkingDay> days) {
	}

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	@DisplayName("Kapalı günü de olan yedi günlük hafta, sırası karışık olsa da kabul edilir (FR-16)")
	void acceptsWeek() {
		List<WorkingDay> days = week(0, 23);
		days.set(2, new WorkingDay(3, null, null));

		assertThat(validator.validate(new WeekForm(days.reversed()))).isEmpty();
	}

	@Test
	@DisplayName("Haftanın her günü girilmelidir (FR-16)")
	void needsEveryDay() {
		assertMessage(null, MISSING_DAY);
		assertMessage(List.of(), MISSING_DAY);
		assertMessage(week(10, 0).subList(0, 6), MISSING_DAY);
	}

	@Test
	@DisplayName("Sekizinci kayıt ve boş kayıt reddedilir (FR-16)")
	void rejectsExtraAndNullDay() {
		List<WorkingDay> eightDays = week(10, 0);
		eightDays.add(new WorkingDay(7, 10, 0));
		List<WorkingDay> nullDay = week(10, 0);
		nullDay.set(6, null);

		assertMessage(eightDays, MISSING_DAY);
		assertMessage(nullDay, MISSING_DAY);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 6, 8})
	@DisplayName("Pazarın yerine başka bir gün numarası yazılırsa hafta reddedilir (FR-16)")
	void rejectsWrongDay(int dayOfWeek) {
		List<WorkingDay> days = week(10, 0);
		days.set(6, new WorkingDay(dayOfWeek, 10, 0));

		assertMessage(days, MISSING_DAY);
	}

	@ParameterizedTest
	@CsvSource({"10,", ",10", "24, 2", "10, 24", "-1, 2", "10, -1"})
	@DisplayName("Tek saati dolu veya saati 0-23 dışında olan gün reddedilir (FR-16)")
	void rejectsWrongHour(Integer openHour, Integer closeHour) {
		List<WorkingDay> days = week(10, 0);
		days.set(3, new WorkingDay(4, openHour, closeHour));

		assertMessage(days, MISSING_HOUR);
	}

	// Yardımcılar

	private List<WorkingDay> week(int openHour, int closeHour) {
		List<WorkingDay> days = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			days.add(new WorkingDay(day, openHour, closeHour));
		}
		return days;
	}

	private void assertMessage(List<WorkingDay> days, String message) {
		assertThat(validator.validate(new WeekForm(days))).extracting("message").containsExactly(message);
	}

}
