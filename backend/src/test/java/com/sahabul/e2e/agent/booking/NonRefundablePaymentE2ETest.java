package com.sahabul.e2e.agent.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.support.MutableClock;
import com.sahabul.util.TurkeyTime;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(MutableClock.class)
class NonRefundablePaymentE2ETest extends BrowserTestBase {

	private static final String GOOD_CARD = "4111111111111111";

	private final LocalDate today = LocalDate.now(TurkeyTime.ZONE);

	@Autowired
	private MutableClock clock;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Maça 3 saatten az kalındığında onay kutusu işaretlenmeden ödenemez, kutu işaretlenince ödeme tamamlanır (FR-29)")
	void requiresAcceptanceForNonRefundablePayment() {
		clock.set(today.atTime(20, 0).atZone(TurkeyTime.ZONE).toInstant());

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + pitch.getId() + "?date=" + today);
		click("slot-22");
		waitForText("selection", "1.500 TL");
		click("hold");

		find("non-refundable");
		type("field-cardHolder", "Örnek Oyuncu");
		type("field-cardNumber", GOOD_CARD);
		type("field-expiry", "1235");
		type("field-cvv", "123");
		click("submit");
		waitForText("error-nonRefundableAccepted", "Ödemek için bu kutuyu işaretle.");

		click("field-nonRefundableAccepted");
		click("submit");
		waitForText("payment-paid", "Rezervasyonun kesinleşti");
	}

}
