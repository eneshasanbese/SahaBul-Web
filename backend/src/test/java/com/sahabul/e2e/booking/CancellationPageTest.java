package com.sahabul.e2e.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

/** Ekran 11 ve 12: oyuncunun rezervasyonları ve iptali. */
class CancellationPageTest extends BrowserTestBase {

	private final LocalDate inTwoDays = LocalDate.now(TurkeyTime.ZONE).plusDays(2);

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Oyuncu rezervasyonunu iptal eder; ücreti iade edilir ve saat boşalır (FR-41)")
	void cancelsBooking() {
		Booking booking = testBusinesses.addPaidBooking(pitch, TurkeyTime.at(inTwoDays, 20));
		loginAs(booking.getPlayer());

		open("/bookings");
		click("booking-" + booking.getId());
		click("cancel-booking");
		waitForText("confirm-dialog", "1.500 TL");
		click("confirm");

		waitForText("status", "İptal edildi");
		waitForText("info-canceller", "Sen");
		waitForText("info-refund-amount", "1.500 TL");
		waitUntilGone("booking-" + booking.getId());
		click("tab-cancelled");
		waitForText("booking-" + booking.getId(), "Sen iptal ettin");

		open("/pitches/" + pitch.getId() + "?date=" + inTwoDays);
		assertThat(find("slot-20").isEnabled()).isTrue();
	}

	@Test
	@DisplayName("İptal penceresinde vazgeçilirse rezervasyon kesin kalır (FR-41)")
	void keepsBooking() {
		Booking booking = testBusinesses.addPaidBooking(pitch, TurkeyTime.at(inTwoDays, 20));
		loginAs(booking.getPlayer());

		open("/bookings/" + booking.getId());
		click("cancel-booking");
		click("cancel");
		waitUntilGone("confirm-dialog");

		open("/bookings/" + booking.getId());
		waitForText("status", "Kesinleşti");
	}

	@Test
	@DisplayName("Maça 3 saatten az kaldıysa iptal düğmesi yoktur (FR-41)")
	void hidesCancelBeforeMatch() {
		// Bir sonraki tam saatin bir saat sonrası: maça 1-2 saat kalmıştır
		Instant soon = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(2));
		Booking booking = testBusinesses.addPaidBooking(pitch, soon);
		loginAs(booking.getPlayer());

		open("/bookings/" + booking.getId());

		waitForText("cancel-note", "Maça 3 saatten az kaldığı için iptal edilemez.");
		assertThat(driver.findElements(By.cssSelector("[data-testid='cancel-booking']"))).isEmpty();
	}

}
