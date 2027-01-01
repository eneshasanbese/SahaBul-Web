package com.sahabul.e2e.access;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Kişiye kapalı sayfalar: girişsiz kişi Giriş'e, giriş yapan kendi ilk sayfasına gider (FR-10). */
class PageAccessTest extends BrowserTestBase {

	@ParameterizedTest
	@ValueSource(strings = {"/bookings", "/calendar", "/businesses", "/account"})
	@DisplayName("Girişsiz kişiye kapalı sayfanın yerine Giriş açılır")
	void sendsGuestToLogin(String address) {
		open(address);

		waitForAddress("/login");
	}

	@ParameterizedTest
	@ValueSource(strings = {"/calendar", "/businesses", "/users", "/complaints"})
	@DisplayName("Oyuncu işletmenin ve yöneticinin sayfalarını açamaz")
	void keepsPlayerOut(String address) {
		loginAs(testUsers.create(UserRole.PLAYER));

		open(address);

		waitForAddress("/pitches");
	}

	@ParameterizedTest
	@ValueSource(strings = {"/bookings", "/businesses", "/complaints"})
	@DisplayName("Sahip oyuncunun ve yöneticinin sayfalarını açamaz")
	void keepsOwnerOut(String address) {
		loginAs(testBusinesses.create().getOwner());

		open(address);

		waitForAddress("/calendar");
	}

	@ParameterizedTest
	@ValueSource(strings = {"/account/employees", "/reports"})
	@DisplayName("Çalışan yalnız sahibe açık sayfaları açamaz")
	void keepsEmployeeOut(String address) {
		loginAs(testBusinesses.hire(testBusinesses.create()));

		open(address);

		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Başvurusu onaylanmamış sahip takvimi açamaz")
	void keepsPendingOwnerOut() {
		loginAs(testBusinesses.create(BusinessStatus.PENDING).getOwner());

		open("/calendar");

		waitForAddress("/business");
	}

	@Test
	@DisplayName("Oyuncu başkasının rezervasyonunu göremez; bunu backend engeller")
	void hidesOthersBooking() {
		Business business = testBusinesses.create();
		Instant startsAt = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofDays(2));
		Booking booking = testBusinesses.addBooking(testBusinesses.addPublishedPitch(business), startsAt);
		loginAs(testUsers.create(UserRole.PLAYER));

		open("/bookings/" + booking.getId());

		waitForText("booking-missing", "Rezervasyon bulunamadı");
	}

}
