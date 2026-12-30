package com.sahabul.e2e.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 17: işletmenin takvimi. */
class CalendarPageTest extends BrowserTestBase {

	private final LocalDate inTwoDays = LocalDate.now(TurkeyTime.ZONE).plusDays(2);

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@Test
	@DisplayName("Sahip iki saati kapatır, oyuncuya dolu görünürler; açtığı saat yeniden boşalır (FR-20)")
	void closesAndReopensSlots() {
		loginAs(business.getOwner());
		openCalendar();
		click("slot-20");
		click("close-slots");
		select("field-end", "22:00");
		click("submit");
		waitUntilGone("close-slots-dialog");
		waitForText("slot-20", "Kapalı");
		waitForText("slot-21", "Kapalı");
		waitForText("slot-22", "Boş");

		click("slot-21");
		waitForText("confirm-dialog", "Saat açılsın mı?");
		click("confirm");
		waitForText("slot-21", "Boş");

		logOut();
		openPitch();
		assertThat(find("slot-20").isEnabled()).isFalse();
		assertThat(find("slot-21").isEnabled()).isTrue();
	}

	@Test
	@DisplayName("Çalışan telefon rezervasyonu girer; müşteri takvimde görünür, saat oyuncuya dolar (FR-30)")
	void addsPhoneBooking() {
		loginAs(testBusinesses.hire(business));
		openCalendar();
		click("slot-20");
		click("phone-booking");
		type("field-customerName", "Örnek Müşteri");
		type("field-customerPhone", "5000000009");
		click("submit");
		waitUntilGone("phone-booking-dialog");
		waitForText("slot-20", "Örnek Müşteri");

		logOut();
		openPitch();
		assertThat(find("slot-20").isEnabled()).isFalse();
	}

	@Test
	@DisplayName("Rezervasyonu olan saat kapatılamaz, engelleyen rezervasyon gösterilir (FR-21)")
	void showsConflict() {
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(inTwoDays, 21));
		loginAs(business.getOwner());
		openCalendar();
		click("slot-20");
		click("close-slots");
		select("field-end", "22:00");
		click("submit");

		waitForText("conflict-dialog", "Saatler kapatılamadı");
		waitForText("conflict-" + booking.getId(), booking.getPlayer().getFullName());
		click("close-conflicts");
		waitForText("slot-20", "Boş");
	}

	@Test
	@DisplayName("Sahip rezervasyonu yalnız gerekçe yazarak iptal eder; oyuncu gerekçeyi görür (FR-42)")
	void cancelsWithReason() {
		Booking booking = testBusinesses.addPaidBooking(pitch, TurkeyTime.at(inTwoDays, 20));
		loginAs(business.getOwner());
		openCalendar();
		click("slot-20");
		click("cancel-booking");
		click("confirm");
		waitForText("error-reason", "Gerekçeyi yaz.");
		type("field-reason", "Zemin bakımda.");
		click("confirm");
		waitForText("status", "İptal edildi");

		loginAs(booking.getPlayer());
		open("/bookings/" + booking.getId());
		waitForText("info-canceller", "İşletme");
		waitForText("info-reason", "Zemin bakımda.");
		waitForText("info-refund-amount", "1.500 TL");
	}

	private void openCalendar() {
		open("/calendar?date=" + inTwoDays);
	}

	private void openPitch() {
		open("/pitches/" + pitch.getId() + "?date=" + inTwoDays);
	}

	private void logOut() {
		click("logout");
		waitForAddress("/login");
	}

}
