package com.sahabul.dto.calendar;

import com.sahabul.util.Texts;
import com.sahabul.validation.ValidPhone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Telefonla arayan müşteri için girilen rezervasyon. Fiyatı istekten alınmaz, backend hesaplar. */
public record PhoneBookingRequest(
		@NotNull(message = "Bir saat seç.") Instant startsAt,
		@NotBlank(message = "Müşterinin adını yaz.")
		@Size(max = 100, message = "Müşterinin adı en çok 100 karakter olabilir.") String customerName,
		@ValidPhone String customerPhone) {

	public PhoneBookingRequest {
		customerName = Texts.strip(customerName);
	}

}
