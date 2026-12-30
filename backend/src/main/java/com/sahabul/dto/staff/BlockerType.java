package com.sahabul.dto.staff;

/** Oyuncunun daveti kabul etmesini engelleyen kaydın türü (FR-67). */
public enum BlockerType {

	/** Süresi dolmamış ayırma. */
	HOLD,

	/** Başlamamış, kesinleşmiş rezervasyon. */
	BOOKING,

	/** Açık ilan. */
	AD,

	/** Cevap bekleyen katılma isteği. */
	JOIN_REQUEST,

	/** Kabul edildiği, başlamamış maç. */
	PARTICIPATION

}
