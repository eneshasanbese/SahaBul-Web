package com.sahabul.service.event;

import com.sahabul.util.TurkeyTime;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Bildirim açıklamalarında geçen saha, maç ve para yazımı. */
public final class NotificationTexts {

	private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

	private static final DateTimeFormatter SHORT_DATE_TIME = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", TURKISH)
			.withZone(TurkeyTime.ZONE);

	private NotificationTexts() {
	}

	/** "Merkez Halı Saha · A Sahası" */
	public static String pitch(String businessName, String pitchName) {
		return businessName + " · " + pitchName;
	}

	/** "A Sahası, Cmt 26 Ara, 21:00" */
	public static String match(String place, Instant startsAt) {
		return place + ", " + SHORT_DATE_TIME.format(startsAt);
	}

	/** "1.500 TL"; kuruş varsa "1.250,50 TL" */
	public static String money(BigDecimal amount) {
		boolean hasCents = amount.stripTrailingZeros().scale() > 0;
		String pattern = hasCents ? "#,##0.00" : "#,##0";
		return new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(TURKISH)).format(amount) + " TL";
	}

}
