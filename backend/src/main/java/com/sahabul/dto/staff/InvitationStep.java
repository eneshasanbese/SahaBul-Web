package com.sahabul.dto.staff;

/** Kodu doğru giren kişinin sıradaki adımı; hesabının durumuna göredir (FR-67). */
public enum InvitationStep {

	/** Hesabı yok veya kaydını tamamlamamış: telefonunu ve parolasını yazar. */
	REGISTER,

	/** Hesabı pasif: yalnız yeni parolasını yazar. */
	SET_PASSWORD,

	/** Oyuncu hesabı var: giriş yapar, daveti oyuncu olarak kabul eder. */
	LOGIN

}
