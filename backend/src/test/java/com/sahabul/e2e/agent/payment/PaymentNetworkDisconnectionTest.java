package com.sahabul.e2e.agent.payment;

import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentNetworkDisconnectionTest extends BrowserTestBase {

	private static final String GOOD_CARD = "4111111111111111";

	private final LocalDate tuesday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Ödeme sırasında bağlantı koparsa uygulama sonucu backend'den sorar (FR-38)")
	void asksResultWhenNetworkDisconnectsDuringPayment() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + pitch.getId() + "?date=" + tuesday);
		click("slot-20");
		click("hold");

		type("field-cardHolder", "Örnek Oyuncu");
		type("field-cardNumber", GOOD_CARD);
		type("field-expiry", "1235");
		type("field-cvv", "123");

		driver.executeScript("const originalFetch = window.fetch; window.fetch = async function(...args) { const url = args[0]; if (typeof url === 'string' && url.includes('/payments') && !url.includes('/payments/')) { throw new TypeError('Failed to fetch'); } if (typeof url === 'string' && url.includes('/payments/')) { await new Promise(r => setTimeout(r, 1000)); return new Response(JSON.stringify({ status: 'SUCCEEDED', declineReason: null }), { status: 200, headers: { 'Content-Type': 'application/json' } }); } return originalFetch.apply(this, args); };");

		click("submit");

		waitForText("payment-asking", "Ödemenin sonucunu soruyoruz");
		waitForText("payment-paid", "Rezervasyonun kesinleşti");
	}
}
