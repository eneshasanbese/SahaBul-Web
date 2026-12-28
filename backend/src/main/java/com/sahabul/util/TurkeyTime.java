package com.sahabul.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Türkiye'nin tarih ve saatini veritabanındaki zamana ({@link Instant}, UTC) çevirir. */
public final class TurkeyTime {

	public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

	private TurkeyTime() {
	}

	public static Instant at(LocalDate date, int hour) {
		return date.atTime(hour, 0).atZone(ZONE).toInstant();
	}

	public static LocalDate dateOf(Instant instant) {
		return instant.atZone(ZONE).toLocalDate();
	}

	public static int hourOf(Instant instant) {
		return instant.atZone(ZONE).getHour();
	}

}
