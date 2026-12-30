package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.dto.review.ReviewReplyRequest;
import com.sahabul.dto.review.ReviewRequest;

/** Değerlendirme ve cevap yazma. Yazılan metin sonradan değişmez. */
public interface IReviewWritingService {

	/** Oyuncu, oynadığı maçı bir kez değerlendirir (FR-45). Rezervasyonun yeni hâli döner. */
	BookingDetailResponse review(CurrentUser currentUser, Long bookingId, ReviewRequest request);

	/**
	 * Oyuncu, sahası görünen her yoruma; sahip yalnız kendi sahasının yorumuna cevap yazar (FR-47). Kişinin son
	 * cevabının aynısı yeniden yazılmaz. Yorum, bütün cevaplarıyla döner.
	 */
	ReviewResponse reply(CurrentUser currentUser, Long reviewId, ReviewReplyRequest request);

}
