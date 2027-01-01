package com.sahabul.e2e.agent.booking;

import static org.assertj.core.api.Assertions.assertThat;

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

class PaymentTestCardsE2ETest extends BrowserTestBase {

	private final LocalDate tuesday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Ödeme ekranında test kartları listesinden seçilen kart numarası ilgili alana yazılır (FR-40)")
	void selectsTestCard() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + pitch.getId() + "?date=" + tuesday);
		click("slot-20");
		click("hold");
		click("test-cards");
		click("test-card-1111");
		assertThat(find("field-cardNumber").getAttribute("value")).isEqualTo("4111 1111 1111 1111");
	}

}