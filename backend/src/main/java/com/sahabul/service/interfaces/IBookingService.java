package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.booking.BookingCardResponse;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.BookingTab;

/** Rezervasyonları görme (FR-31). Ödenmemiş ayırma rezervasyon sayılmaz. */
public interface IBookingService {

	/** Oyuncunun kendi rezervasyonları. */
	PageResponse<BookingCardResponse> list(CurrentUser currentUser, BookingTab tab, PageQuery page);

	/**
	 * Oyuncu yalnız kendi rezervasyonunu görür, diğerlerinde {@code NOT_FOUND} hatası alır. Sahip ve çalışan başka
	 * işletmenin rezervasyonunda {@code ACCESS_DENIED} hatası alır.
	 */
	BookingDetailResponse detail(CurrentUser currentUser, Long bookingId);

}
