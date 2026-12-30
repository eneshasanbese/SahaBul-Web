package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.PaymentRequest;
import com.sahabul.dto.booking.PaymentResponse;
import java.util.UUID;

/** Ayrılan saatin test kartıyla ödenmesi (FR-34 – FR-38). */
public interface IPaymentService {

	/** Kart kabul edilirse rezervasyon kesinleşir. Aynı istek yeniden gelirse ilk sonuç döner. */
	PaymentResponse pay(CurrentUser currentUser, Long bookingId, PaymentRequest request);

	/** Süren ödemenin bitmesini bekler. Bu kimlikle ödeme denenmediyse {@code NOT_FOUND} hatası verir. */
	PaymentResponse result(CurrentUser currentUser, Long bookingId, UUID requestId);

}
