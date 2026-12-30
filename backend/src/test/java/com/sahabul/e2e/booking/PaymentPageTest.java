package com.sahabul.e2e.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 7, 8 ve 10: sahayı bulma, saat ayırma ve ödeme. */
class PaymentPageTest extends BrowserTestBase {

	private static final String GOOD_CARD = "4111111111111111";

	private static final String POOR_CARD = "4000000000009995";

	/** Hafta içi bir gün; 20:00'nin fiyatı hep 1.500 TL'dir. */
	private final LocalDate tuesday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Oyuncu sahayı adıyla bulur, saati ayırıp öder; saat başkalarına dolu görünür (FR-22, FR-27, FR-34)")
	void findsPitchAndPays() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches");
		type("search", "örnek halı");
		waitForText("result-count", "1 saha bulundu");
		click("pitch-" + pitch.getId());
		click("day-" + tuesday);
		click("slot-20");
		waitForText("selection", "1.500 TL");
		click("hold");

		pay(GOOD_CARD);
		waitForText("payment-paid", "Rezervasyonun kesinleşti");
		click("open-booking");
		waitForText("status", "Kesinleşti");
		waitForText("info-hour", "20:00–21:00");
		waitForText("info-price", "1.500 TL");

		loginAs(testUsers.create(UserRole.PLAYER));
		openPitch();
		assertThat(find("slot-20").isEnabled()).isFalse();
		assertThat(find("slot-21").isEnabled()).isTrue();
	}

	@Test
	@DisplayName("Bakiyesi yetersiz kartla ödenmez, ardından başka kartla ödenir (FR-34)")
	void paysWithOtherCardAfterDecline() {
		loginAs(testUsers.create(UserRole.PLAYER));
		openPitch();
		click("slot-20");
		click("hold");

		pay(POOR_CARD);
		waitForText("error-cardNumber", "Bakiye yetersiz. Başka bir kartla dene.");

		// Test kartları penceresi, kart alanına çalışan kartın numarasını yazar
		click("test-cards");
		click("test-card-1111");
		click("submit");
		find("payment-paid");
	}

	@Test
	@DisplayName("Ödemeden çıkıp saati bırakınca saat boşalır (FR-27)")
	void releasesSlot() {
		loginAs(testUsers.create(UserRole.PLAYER));
		openPitch();
		click("slot-20");
		click("hold");
		find("payment-form");

		click("back");
		waitForText("confirm-dialog", "Ödemeden çıkılsın mı?");
		click("confirm");
		waitForAddress("/pitches/" + pitch.getId());

		openPitch();
		assertThat(find("slot-20").isEnabled()).isTrue();
	}

	@Test
	@DisplayName("Girişsiz kişiden saat ayırırken giriş istenir; girişten sonra seçtiği saate döner (FR-27)")
	void returnsToSlotAfterLogin() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);

		openPitch();
		click("slot-20");
		click("hold");
		click("dialog-login");
		waitForAddress("/login");
		type("field-email", player.getEmail());
		type("field-password", PASSWORD);
		click("submit");

		waitForAddress("/pitches/" + pitch.getId());
		waitForText("selection", "20:00–21:00");
		click("hold");
		find("payment-form");
	}

	private void openPitch() {
		open("/pitches/" + pitch.getId() + "?date=" + tuesday);
	}

	private void pay(String cardNumber) {
		type("field-cardHolder", "Örnek Oyuncu");
		type("field-cardNumber", cardNumber);
		type("field-expiry", "1235");
		type("field-cvv", "123");
		click("submit");
	}

}
