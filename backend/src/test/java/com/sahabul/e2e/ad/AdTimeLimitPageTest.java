package com.sahabul.e2e.ad;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.support.MutableClock;
import com.sahabul.util.TurkeyTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Ekran 12, 14 ve 15: ilanlarda maça 1 saat ve 30 dakika kala değişenler. */
@Import(MutableClock.class)
class AdTimeLimitPageTest extends BrowserTestBase {

	private final Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);

	@Autowired
	private MutableClock clock;

	private Booking booking;

	@BeforeEach
	void prepareBooking() {
		clock.reset();
		booking = testBusinesses.addPaidBooking(testBusinesses.addPublishedPitch(testBusinesses.create()), match);
	}

	@Test
	@DisplayName("Maça 1 saatten az kala istek gönderen uyarılır, kabul edilmiş oyuncu vazgeçemez (FR-54)")
	void cannotLeaveInLastHour() {
		PlayerAd ad = testAds.add(booking);
		AdPosition row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 2);
		User participant = testUsers.create(UserRole.PLAYER);
		testAds.addRequest(row, participant, JoinRequestStatus.ACCEPTED);
		setMinutesToMatch(45);

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/ads/" + ad.getId());
		waitForText("last-hour", "Maça 1 saatten az kaldı.");

		loginAs(participant);
		open("/ads/" + ad.getId());
		waitForText("request-note", "Maça 1 saatten az kaldığı için vazgeçemezsin.");
		waitUntilGone("leave");
	}

	@Test
	@DisplayName("Çıkarma penceresi açıkken maça 1 saatten az kaldıysa oyuncu çıkarılmaz ve nedeni yazılır (FR-72)")
	void cannotRemoveInLastHour() {
		PlayerAd ad = testAds.add(booking);
		AdPosition row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 2);
		JoinRequest request = testAds.addRequest(row, JoinRequestStatus.ACCEPTED);
		loginAs(booking.getPlayer());
		open("/ads/" + ad.getId());
		click("remove-" + request.getId());

		setMinutesToMatch(45);
		click("confirm");
		waitForText("confirm-dialog", "Maça 1 saatten az kaldığı için oyuncu çıkarılamaz.");

		click("cancel");
		waitUntilGone("remove-" + request.getId());
		find("participant-" + request.getId());
	}

	@Test
	@DisplayName("Form açıkken maça 30 dakikadan az kaldıysa ilan açılmaz, rezervasyona dönülür (FR-55)")
	void cannotOpenAdInLastHalfHour() {
		loginAs(booking.getPlayer());
		open("/bookings/" + booking.getId());
		click("new-ad");
		select("field-position-1", "Kaleci");
		type("field-count-1", "1");
		type("field-fee-1", "0");

		setMinutesToMatch(20);
		click("submit");

		waitForText("strip", "Maça 30 dakikadan az kaldığı için ilan açılamaz.");
		waitForAddress("/bookings/" + booking.getId());
		waitUntilGone("new-ad");
	}

	private void setMinutesToMatch(int minutes) {
		clock.set(match.minus(Duration.ofMinutes(minutes)));
	}

}
