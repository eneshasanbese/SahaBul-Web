package com.sahabul.service.interfaces;

import com.sahabul.dto.pitch.BookingConflictResponse;
import java.util.List;

/**
 * Sahanın takvimini değiştiren işlemlerin ortak başlangıcı. Çağıranın açık bir transaction'ı olmalıdır;
 * kilit onun sonuna kadar kalır.
 */
public interface IPitchScheduleService {

	/** Sahayı kilitler ve süresinde ödenmemiş ayırmaları kapatır. Saha yoksa {@code NOT_FOUND} hatası verir. */
	void lock(Long pitchId);

	/** Başlamamış rezervasyonlar ve ayrılmış saatler, saat sırasıyla. {@link #lock}'tan sonra çağrılır. */
	List<BookingConflictResponse> upcoming(Long pitchId);

}
