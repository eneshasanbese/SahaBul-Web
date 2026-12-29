package com.sahabul.util;

public final class Texts {

	private Texts() {
	}

	/** Baştaki ve sondaki boşlukları atar. İstekte gelmeyen alan {@code null} kalır. */
	public static String strip(String text) {
		return text == null ? null : text.strip();
	}

}
