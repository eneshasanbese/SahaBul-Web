package com.sahabul.service.schedule;

import com.sahabul.dto.report.OccupancyRow;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Açık ve dolu saatleri haftanın gününe ve saate göre sayar; veritabanına erişmez (FR-59). */
public final class Occupancy {

	private static final int HOURS_IN_DAY = 24;

	private static final int DAYS_IN_WEEK = 7;

	private final int[][] openHours = new int[HOURS_IN_DAY][DAYS_IN_WEEK];

	private final int[][] bookedHours = new int[HOURS_IN_DAY][DAYS_IN_WEEK];

	private int openTotal;

	private int bookedTotal;

	/** Bir açık saat ekler. {@code day}, saatin başladığı takvim günüdür. */
	public void add(DayOfWeek day, int hour, boolean booked) {
		int column = day.getValue() - 1;
		openHours[hour][column]++;
		openTotal++;
		if (booked) {
			bookedHours[hour][column]++;
			bookedTotal++;
		}
	}

	public int openTotal() {
		return openTotal;
	}

	public int bookedTotal() {
		return bookedTotal;
	}

	/** Bütün saatlerin doluluk yüzdesi; açık saat yoksa {@code null}. */
	public Integer percent() {
		return percent(bookedTotal, openTotal);
	}

	/** Saat sırasıyla, haftanın en az bir gününde açık olan saatler. */
	public List<OccupancyRow> rows() {
		List<OccupancyRow> rows = new ArrayList<>();
		for (int hour = 0; hour < HOURS_IN_DAY; hour++) {
			List<Integer> percents = new ArrayList<>();
			for (int column = 0; column < DAYS_IN_WEEK; column++) {
				percents.add(percent(bookedHours[hour][column], openHours[hour][column]));
			}
			if (percents.stream().anyMatch(Objects::nonNull)) {
				rows.add(new OccupancyRow(hour, percents));
			}
		}
		return rows;
	}

	/** En yakın tam sayı; yarım yukarı yuvarlanır. */
	private static Integer percent(int booked, int open) {
		return open == 0 ? null : (200 * booked + open) / (2 * open);
	}

}
