package com.sahabul.unit.enums;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationTypeTest {

	@ParameterizedTest
	@CsvSource({
			"BOOKING_CONFIRMED, BOOKING",
			"BOOKING_CANCELLED, BOOKING",
			"REFUND_ISSUED, BOOKING",
			"REVIEW_REPLIED, REVIEW",
			"JOIN_REQUEST_RECEIVED, AD",
			"PARTICIPANT_LEFT, AD",
			"JOIN_REQUEST_ACCEPTED, AD",
			"JOIN_REQUEST_REJECTED, AD",
			"PARTICIPANT_REMOVED, AD",
			"AD_CANCELLED, AD",
			"NEW_BOOKING, BOOKING",
			"BOOKING_CANCELLED_FOR_BUSINESS, BOOKING",
			"APPLICATION_DECIDED, BUSINESS",
			"NEW_REVIEW, REVIEW"
	})
	@DisplayName("Her bildirim türü, dokununca hangi kaydın açılacağını bilir (FR-57)")
	void knowsTargetType(NotificationType type, NotificationTargetType expected) {
		assertThat(type.getTargetType()).isEqualTo(expected);
	}

	@Test
	@DisplayName("Çalışan yalnız rezervasyon, sahip ayrıca başvuru ve yorum bildirimlerini alır (FR-57)")
	void knowsBusinessTypes() {
		assertThat(NotificationType.of(UserRole.EMPLOYEE)).containsExactlyInAnyOrder(NotificationType.NEW_BOOKING,
				NotificationType.BOOKING_CANCELLED_FOR_BUSINESS);
		assertThat(NotificationType.of(UserRole.OWNER)).containsExactlyInAnyOrder(NotificationType.NEW_BOOKING,
				NotificationType.BOOKING_CANCELLED_FOR_BUSINESS, NotificationType.APPLICATION_DECIDED,
				NotificationType.NEW_REVIEW);
	}

	@Test
	@DisplayName("Oyuncu, işletmeye gitmeyen bütün bildirimleri alır; yönetici bildirim almaz (FR-57)")
	void knowsPlayerTypes() {
		assertThat(NotificationType.of(UserRole.PLAYER)).hasSize(10)
				.doesNotContainAnyElementsOf(NotificationType.of(UserRole.OWNER));
		assertThat(NotificationType.of(UserRole.ADMIN)).isEmpty();
	}

}
