package com.sahabul.service.interfaces;

import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import java.time.Instant;

/**
 * Bir saatin ayrılabilir olup olmadığının tek kontrol yeri. Çağıranın açık bir transaction'ı olmalıdır; sahanın
 * kilidi onun sonuna kadar kalır.
 */
public interface ISlotService {

	/** Bugünden en çok bu kadar gün sonrasının saatleri seçilebilir (FR-26). */
	int DAYS_AHEAD = 14;

	/**
	 * Sahayı kilitler ve saatin boş olduğunu doğrular. Saat seçilemezse {@code SLOT_NOT_BOOKABLE}, dolu veya
	 * kapalıysa {@code SLOT_TAKEN} hatası verir.
	 */
	OpenSlot lockBookable(Long pitchId, Instant startsAt);

	/**
	 * Verilen çalışma saatlerine göre o anda başlayan saat. Saha o saatte kapalıysa, saat başladıysa veya 14. günden
	 * sonraysa {@code SLOT_NOT_BOOKABLE} hatası verir. Saatin dolu olup olmadığına bakmaz.
	 */
	OpenSlot requireSelectable(PitchHours hours, Instant startsAt);

}
