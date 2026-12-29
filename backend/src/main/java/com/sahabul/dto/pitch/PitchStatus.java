package com.sahabul.dto.pitch;

/** Sahanın ekranda yazan durumu. Veritabanında tutulmaz, her okumada hesaplanır. */
public enum PitchStatus {

	UNPUBLISHED,

	HOURS_MISSING,

	PRICES_MISSING,

	PUBLISHED;

	/** Birden çok koşul sağlanıyorsa ilki geçerlidir. */
	public static PitchStatus of(boolean published, boolean hoursMissing, boolean pricesMissing) {
		if (!published) {
			return UNPUBLISHED;
		}
		if (hoursMissing) {
			return HOURS_MISSING;
		}
		return pricesMissing ? PRICES_MISSING : PUBLISHED;
	}

}
