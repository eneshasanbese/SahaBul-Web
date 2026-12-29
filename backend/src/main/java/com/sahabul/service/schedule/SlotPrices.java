package com.sahabul.service.schedule;

import com.sahabul.entity.Pitch;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Optional;

/** Bir saatin fiyatı (FR-17, FR-18). */
public final class SlotPrices {

	private SlotPrices() {
	}

	/** Dört fiyattan biri veya akşamın başlangıcı girilmemiş. */
	public static boolean missing(Pitch pitch) {
		return pitch.getWeekdayDayPrice() == null || pitch.getWeekdayEveningPrice() == null
				|| pitch.getWeekendDayPrice() == null || pitch.getWeekendEveningPrice() == null
				|| pitch.getEveningStartHour() == null;
	}

	/** Saatin fiyatı; sahanın fiyatları eksikse boş. */
	public static Optional<BigDecimal> of(Pitch pitch, OpenSlot slot) {
		if (missing(pitch)) {
			return Optional.empty();
		}
		// Gece yarısından sonraki saat, başladığı çalışma gününün akşam fiyatıyla satılır
		boolean evening = slot.isAfterMidnight() || slot.hour() >= pitch.getEveningStartHour();
		if (isWeekend(slot.workingDay().getDayOfWeek())) {
			return Optional.of(evening ? pitch.getWeekendEveningPrice() : pitch.getWeekendDayPrice());
		}
		return Optional.of(evening ? pitch.getWeekdayEveningPrice() : pitch.getWeekdayDayPrice());
	}

	private static boolean isWeekend(DayOfWeek day) {
		return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
	}

}
