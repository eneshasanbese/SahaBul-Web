package com.sahabul.unit.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.DeclineReason;
import com.sahabul.service.payment.TestCards;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TestCardsTest {

	@Test
	@DisplayName("Başarılı test kartından ödeme alınır (FR-36)")
	void acceptsSuccessfulCard() {
		assertThat(TestCards.decline("4111111111111111")).isEmpty();
	}

	@Test
	@DisplayName("Diğer iki test kartı kendi nedeniyle reddedilir (FR-37)")
	void declinesWithReasonOfCard() {
		assertThat(TestCards.decline("4000000000009995")).contains(DeclineReason.INSUFFICIENT_FUNDS);
		assertThat(TestCards.decline("4000000000000002")).contains(DeclineReason.CARD_DECLINED);
	}

	@Test
	@DisplayName("Test kartı olmayan numara reddedilir (FR-37)")
	void declinesOtherCards() {
		assertThat(TestCards.decline("5555555555554444")).contains(DeclineReason.NOT_TEST_CARD);
	}

}
