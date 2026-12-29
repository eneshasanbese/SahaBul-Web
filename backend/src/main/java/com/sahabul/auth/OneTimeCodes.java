package com.sahabul.auth;

import java.security.SecureRandom;

/** E-postayla gönderilen 6 haneli kod. */
public final class OneTimeCodes {

	/** İstekteki kodun biçimi ve biçim yanlışsa gösterilen yazı. */
	public static final String PATTERN = "[0-9]{6}";

	public static final String PATTERN_MESSAGE = "6 haneli kodu yaz.";

	private static final SecureRandom RANDOM = new SecureRandom();

	private OneTimeCodes() {
	}

	/** 000000 ile 999999 arasında rastgele kod; baştaki sıfırlar korunur. */
	public static String generate() {
		return String.format("%06d", RANDOM.nextInt(1_000_000));
	}

}
