package com.sahabul.dto.booking;

import com.sahabul.validation.ValidCardExpiry;
import com.sahabul.validation.ValidCardNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

/**
 * Bir ödeme denemesi. Kart bilgisi hiçbir yere yazılmaz; tutar istekte yoktur, backend hesaplar.
 *
 * @param requestId uygulamanın her deneme için ürettiği kimlik; aynı istek yeniden gelirse bununla tanınır
 * @param nonRefundableAccepted iptal ve iade edilemeyeceği kabul edildi mi; gönderilmezse kabul edilmemiştir
 */
public record PaymentRequest(
		@NotNull(message = "Ödeme isteğinin kimliği eksik.") UUID requestId,
		@NotBlank(message = "Kart üzerindeki ismi yaz.") String cardHolder,
		@ValidCardNumber String cardNumber,
		@ValidCardExpiry String expiry,
		@NotNull(message = "CVV 3 hane olmalı.")
		@Pattern(regexp = "[0-9]{3}", message = "CVV 3 hane olmalı.") String cvv,
		Boolean nonRefundableAccepted) {

	/** Kart bilgisi loga düşmesin diye yalnız kimlik yazılır (FR-39). */
	@Override
	public String toString() {
		return "PaymentRequest[requestId=" + requestId + "]";
	}

}
