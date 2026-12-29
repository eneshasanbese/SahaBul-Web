package com.sahabul.util;

public final class Texts {

	private Texts() {
	}

	/** Baştaki ve sondaki boşlukları atar. İstekte gelmeyen alan {@code null} kalır. */
	public static String strip(String text) {
		return text == null ? null : text.strip();
	}

	/** {@link #strip} gibi; geriye bir şey kalmazsa {@code null} döner. İsteğe bağlı alanlar içindir. */
	public static String stripToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}

}
