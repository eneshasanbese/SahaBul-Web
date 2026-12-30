package com.sahabul.dto.staff;

/** Davet edilen kişinin durumu. Veritabanında tutulmaz, her okumada hesaplanır. */
public enum RecipientStatus {

	/** Kabul etti; sonradan çıkarılsa da böyle kalır. */
	ACCEPTED,

	CANCELLED,

	/** Aranan sayı, kişi kabul etmeden doldu. */
	FULL,

	EXPIRED,

	/** Şimdiki kodunun e-postası gitmedi. */
	NOT_SENT,

	/** 5 yanlış deneme yapıldı. */
	LOCKED,

	WAITING

}
