package com.sahabul.unit.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sonu Z ile biten zamanlar UTC'dir; Türkiye 3 saat ileridedir. */
class TurkeyTimeTest {

	@Test
	@DisplayName("Türkiye'de saat 21, UTC'de 18'dir")
	void convertsTurkishHourToInstant() {
		LocalDate date = LocalDate.of(2027, 1, 10);

		Instant instant = TurkeyTime.at(date, 21);

		assertThat(instant).isEqualTo(Instant.parse("2027-01-10T18:00:00Z"));
	}

	@Test
	@DisplayName("UTC'de gece 22.30 iken Türkiye'de ertesi gün başlamıştır")
	void findsTurkishDate() {
		Instant instant = Instant.parse("2027-01-10T22:30:00Z");

		LocalDate date = TurkeyTime.dateOf(instant);

		assertThat(date).isEqualTo(LocalDate.of(2027, 1, 11));
	}

	@Test
	@DisplayName("UTC'de gece 22.30 iken Türkiye'de saat 1'dir")
	void findsTurkishHour() {
		Instant instant = Instant.parse("2027-01-10T22:30:00Z");

		int hour = TurkeyTime.hourOf(instant);

		assertThat(hour).isEqualTo(1);
	}

}
