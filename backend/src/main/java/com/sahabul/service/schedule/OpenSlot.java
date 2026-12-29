package com.sahabul.service.schedule;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Sahanın açık olduğu bir saat. {@code date} takvim günü, {@code workingDay} saatin bağlı olduğu çalışma günüdür;
 * gece yarısından sonraki saatte ikisi farklıdır.
 */
public record OpenSlot(Instant startsAt, int hour, LocalDate date, LocalDate workingDay) {

	/** Önceki çalışma gününden bu güne taşan saat mi? */
	public boolean isAfterMidnight() {
		return !date.equals(workingDay);
	}

}
