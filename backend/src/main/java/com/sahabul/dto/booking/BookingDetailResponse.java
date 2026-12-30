package com.sahabul.dto.booking;

import com.sahabul.dto.ad.BookingAdResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Rezervasyonun, soran kişinin rolüne göre doldurulan ayrıntısı.
 *
 * @param cancellable soran kişi rezervasyonu şu an iptal edebilir mi
 * @param customer müşterinin bilgisi; oyuncuya gelmez
 * @param cancellation iptal edilmediyse {@code null}
 * @param refund yalnız oyuncuya, iptal edilmişse gelir
 * @param review yalnız oyuncuya gelir; yoksa veya kaldırıldıysa {@code null}
 * @param reviewable oyuncu maçı şu an değerlendirebilir mi; diğer rollerde {@code false}
 * @param ad yalnız oyuncuya gelir; açık veya dolmuş ilanı yoksa {@code null}
 * @param adAllowed oyuncu şu an ilan açabilir mi; diğer rollerde {@code false}
 */
public record BookingDetailResponse(Long id, BookingStatus status, BookingSource source, Instant startsAt,
		BigDecimal price, Long pitchId, String businessName, String pitchName, String districtName,
		String provinceName, String address, boolean started, boolean ended, boolean cancellable, Customer customer,
		Cancellation cancellation, RefundInfo refund, ReviewResponse review, boolean reviewable,
		BookingAdResponse ad, boolean adAllowed) {

	/** {@code enteredByName}: telefon rezervasyonunu giren kişi; uygulama rezervasyonunda {@code null}. */
	public record Customer(String fullName, String phone, String enteredByName) {
	}

	/** {@code name}: iptal edenin adı; oyuncuya gelmez. {@code reason}: oyuncu iptal ettiyse {@code null}. */
	public record Cancellation(Instant cancelledAt, UserRole role, String name, String reason) {
	}

	public record RefundInfo(BigDecimal amount, Instant refundedAt) {
	}

}
