package com.sahabul.dto.calendar;

/** İşletme takvimindeki bir saatin türü (Ekran 17). */
public enum SlotType {

	/** Uygulamadan yapılan rezervasyon. */
	APP,

	/** Telefon rezervasyonu. */
	PHONE,

	/** Bir oyuncunun ödemesi bekleniyor. */
	HELD,

	/** Sahip veya çalışan kapattı. */
	CLOSED,

	FREE

}
