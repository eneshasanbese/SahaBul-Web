package com.sahabul.unit.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.dto.report.OccupancyRow;
import com.sahabul.service.schedule.Occupancy;
import java.time.DayOfWeek;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OccupancyTest {

	@ParameterizedTest
	@CsvSource({"23, 40, 58", "1, 3, 33", "2, 3, 67", "1, 200, 1", "1, 201, 0", "0, 5, 0", "5, 5, 100"})
	@DisplayName("Doluluk en yakın tam sayıya, yarım yukarı yuvarlanır (FR-59)")
	void roundsPercent(int booked, int open, int percent) {
		Occupancy occupancy = new Occupancy();
		for (int i = 0; i < open; i++) {
			occupancy.add(DayOfWeek.MONDAY, 20, i < booked);
		}

		assertThat(occupancy.openTotal()).isEqualTo(open);
		assertThat(occupancy.bookedTotal()).isEqualTo(booked);
		assertThat(occupancy.percent()).isEqualTo(percent);
		assertThat(occupancy.rows().getFirst().percents().getFirst()).isEqualTo(percent);
	}

	@Test
	@DisplayName("Açık saat yoksa yüzde de satır da yoktur (FR-59)")
	void hasNoPercentWithoutOpenHours() {
		Occupancy occupancy = new Occupancy();

		assertThat(occupancy.percent()).isNull();
		assertThat(occupancy.rows()).isEmpty();
	}

	@Test
	@DisplayName("Yalnız pazar 23:00 açıksa tek satır gelir, ilk altı günü boştur (FR-59)")
	void showsOnlyOpenCells() {
		Occupancy occupancy = new Occupancy();
		occupancy.add(DayOfWeek.SUNDAY, 23, false);

		assertThat(occupancy.rows())
				.containsExactly(new OccupancyRow(23, Arrays.asList(null, null, null, null, null, null, 0)));
	}

	@Test
	@DisplayName("Satırlar saat sırasıyla gelir, her hücre kendi yüzdesini taşır (FR-59)")
	void sortsRows() {
		Occupancy occupancy = new Occupancy();
		occupancy.add(DayOfWeek.FRIDAY, 20, true);
		occupancy.add(DayOfWeek.MONDAY, 9, true);
		occupancy.add(DayOfWeek.MONDAY, 9, false);

		assertThat(occupancy.rows()).containsExactly(
				new OccupancyRow(9, Arrays.asList(50, null, null, null, null, null, null)),
				new OccupancyRow(20, Arrays.asList(null, null, null, null, 100, null, null)));
	}

}
