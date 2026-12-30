package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.HoldRequest;
import com.sahabul.dto.booking.HoldResponse;

/** Oyuncunun ödeme için saat ayırması (FR-28). */
public interface IHoldService {

	/** Oyuncunun önceki ayırması boşalır, yeni saat ayrılamasa da geri gelmez. */
	HoldResponse hold(CurrentUser currentUser, HoldRequest request);

	/** Ayırma zaten boşalmışsa hata vermez. Ödeme alındıysa {@code BOOKING_ALREADY_PAID} hatası verir. */
	void release(CurrentUser currentUser, Long bookingId);

}
