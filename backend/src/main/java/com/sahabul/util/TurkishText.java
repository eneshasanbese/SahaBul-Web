package com.sahabul.util;

import java.util.Locale;

public final class TurkishText {

	private static final Locale TURKISH = Locale.of("tr");

	private TurkishText() {
	}

	/** Aranan metni, veritabanındaki {@code lower(ad)} ile karşılaştırılacak biçime getirir. */
	public static String searchKey(String text) {
		return text == null ? "" : text.strip().toLowerCase(TURKISH);
	}

}
