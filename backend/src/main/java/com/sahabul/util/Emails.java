package com.sahabul.util;

import java.util.Locale;

public final class Emails {

	private Emails() {
	}

	/** E-postanın veritabanındaki biçimi: boşluksuz ve küçük harfli. */
	public static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

}
