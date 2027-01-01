package com.sahabul.e2e.pitch;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 19, Çalışma saatleri sekmesi. Hazırlanan saha her gün 10:00-00:00 açıktır. */
class PitchHoursPageTest extends BrowserTestBase {

	private final LocalDate today = LocalDate.now(TurkeyTime.ZONE);

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@Test
	@DisplayName("Çalışan pazartesiyi kapatır; değişiklik kaydedilince geçerli olur (FR-16)")
	void closesDay() {
		loginAs(testBusinesses.hire(business));
		openHours();

		click("hours-1");
		click("field-isOpen");
		click("apply-hours");
		waitForText("hours-1", "Değişti");
		click("submit");
		waitForText("strip", "Değişiklikler kaydedildi.");

		openHours();
		waitForText("hours-1", "Kapalı");
		waitForText("hours-2", "10:00–00:00");
	}

	@Test
	@DisplayName("İleri tarihli değişiklik bugünün saatlerini değiştirmez, ne zaman başlayacağı yazılır (FR-16)")
	void schedulesChange() {
		LocalDate nextMonth = today.plusMonths(1).withDayOfMonth(1);
		loginAs(business.getOwner());
		openHours();

		click("field-validFrom");
		click("next-month");
		click("day-" + nextMonth);
		click("hours-1");
		click("field-isOpen");
		click("apply-hours");
		click("submit");

		waitForText("change-" + nextMonth, "değişecek: pazartesi kapalı.");
		openHours();
		waitForText("hours-1", "10:00–00:00");
	}

	@Test
	@DisplayName("Saati girilmemiş gün varken kaydedilmez")
	void requiresEveryDay() {
		Pitch newPitch = testBusinesses.addPitch(business, "B Sahası");
		loginAs(business.getOwner());
		open("/my-pitches/" + newPitch.getId() + "?tab=hours");

		click("hours-1");
		click("apply-hours");
		waitForText("error-hours", "Açılış ve kapanış saatini seç.");
		select("field-openHour", "10:00");
		select("field-closeHour", "22:00");
		click("apply-hours");
		click("submit");

		waitForText("error-days", "Bütün günlerin saatini gir veya günü kapalı işaretle.");
	}

	@Test
	@DisplayName("Bir günün kapanışı ertesi günün açılışını geçemez (FR-16)")
	void rejectsOverlappingDays() {
		loginAs(business.getOwner());
		openHours();

		// Cuma 12:00'de açılıp cumartesi 11:00'de kapanır; cumartesi ise 10:00'da açılır
		click("hours-5");
		select("field-openHour", "12:00");
		select("field-closeHour", "11:00");
		click("apply-hours");
		click("submit");

		waitForText("error-days", "Cuma, cumartesi 11:00'de kapanıyor ama cumartesi 10:00'da açılıyor.");
	}

	@Test
	@DisplayName("Yeni saatlerin dışında rezervasyon kalıyorsa saatler değişmez, rezervasyon gösterilir (FR-21)")
	void showsConflict() {
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(today.plusDays(2), 20));
		loginAs(business.getOwner());
		openHours();

		click("hours-1");
		select("field-closeHour", "18:00");
		click("field-everyDay");
		click("apply-hours");
		click("submit");

		waitForText("conflict-dialog", "Çalışma saatleri değiştirilemedi");
		waitForText("conflict-" + booking.getId(), booking.getPlayer().getFullName());
		openHours();
		waitForText("hours-1", "10:00–00:00");
	}

	private void openHours() {
		open("/my-pitches/" + pitch.getId() + "?tab=hours");
	}

}
