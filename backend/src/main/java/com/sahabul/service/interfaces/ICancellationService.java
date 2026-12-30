package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.CancellationRequest;

/**
 * Rezervasyon iptali. Uygulamadan yapılan rezervasyonun ücreti iptalle birlikte iade edilir (FR-44). İkisi de
 * rezervasyonun iptal edilmiş hâlini döndürür.
 */
public interface ICancellationService {

	/** Oyuncu kendi rezervasyonunu, maça en az 3 saat kala iptal eder (FR-41). */
	BookingDetailResponse cancelOwn(CurrentUser currentUser, Long bookingId);

	/** Sahip, çalışan veya yönetici, maç başlayana kadar gerekçeyle iptal eder (FR-42, FR-69). */
	BookingDetailResponse cancelByStaff(CurrentUser currentUser, Long bookingId, CancellationRequest request);

}
