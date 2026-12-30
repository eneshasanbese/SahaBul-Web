package com.sahabul.service.payment;

import com.sahabul.enums.DeclineReason;
import java.util.Optional;

/** Gerçek ödeme alınmaz; sonucu yalnız kartın numarası belirler (FR-37). */
public final class TestCards {

	private TestCards() {
	}

	/** Kartın reddedilme nedeni; ödeme alınıyorsa boş. */
	public static Optional<DeclineReason> decline(String cardNumber) {
		return switch (cardNumber) {
			case "4111111111111111" -> Optional.empty();
			case "4000000000009995" -> Optional.of(DeclineReason.INSUFFICIENT_FUNDS);
			case "4000000000000002" -> Optional.of(DeclineReason.CARD_DECLINED);
			default -> Optional.of(DeclineReason.NOT_TEST_CARD);
		};
	}

}
