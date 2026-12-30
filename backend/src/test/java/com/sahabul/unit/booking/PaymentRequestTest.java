package com.sahabul.unit.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.dto.booking.PaymentRequest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentRequestTest {

	@Test
	@DisplayName("Ödeme isteği metne çevrilince kart bilgisi yazılmaz (FR-39)")
	void hidesCardInText() {
		UUID requestId = UUID.fromString("0b9f6c1e-5d0a-4c39-9d53-3b0c1f1f7a11");
		PaymentRequest request = new PaymentRequest(requestId, "Örnek Oyuncu", "4111111111111111", "12/40", "123",
				true);

		assertThat(request.toString()).isEqualTo("PaymentRequest[requestId=0b9f6c1e-5d0a-4c39-9d53-3b0c1f1f7a11]");
	}

}
