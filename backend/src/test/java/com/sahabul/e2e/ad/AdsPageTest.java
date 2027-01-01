package com.sahabul.e2e.ad;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

/** Ekran 13: Tüm ilanlar, İlanlarım ve İsteklerim. */
class AdsPageTest extends BrowserTestBase {

	private final LocalDate today = LocalDate.now(TurkeyTime.ZONE);

	private final Instant match = TurkeyTime.at(today.plusDays(2), 20);

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Oyuncu açık ilanları mevkiye göre filtreler, etikete basınca filtre kalkar (FR-50)")
	void filtersByPosition() {
		PlayerAd forwardAd = testAds.addWithForward(testBusinesses.addBooking(pitch, match));
		PlayerAd keeperAd = testAds.add(testBusinesses.addBooking(pitch, match.plusSeconds(3600)));
		testAds.addPosition(keeperAd, PlayerPosition.GOALKEEPER, PlayerLevel.ADVANCED, 2);
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/ads");
		waitForText("result-count", "2 açık ilan");
		waitForText("ad-" + keeperAd.getId(), "2 yer · 150 TL");

		select("field-position", "Kaleci");
		click("apply-filter");

		waitForText("result-count", "1 ilan bulundu");
		find("ad-" + keeperAd.getId());
		waitUntilGone("ad-" + forwardAd.getId());

		click("chip-position");
		waitForText("result-count", "2 açık ilan");
		find("ad-" + forwardAd.getId());
	}

	@Test
	@DisplayName("Oyuncu ilanları maçın gününe ve seviyeye göre filtreler; uyan ilan yoksa bunu görür (FR-50)")
	void filtersByDateAndLevel() {
		PlayerAd ad = testAds.addWithForward(testBusinesses.addBooking(pitch, match));
		PlayerAd laterAd = testAds.addWithForward(testBusinesses.addBooking(pitch, TurkeyTime.at(today.plusDays(5), 20)));
		loginAs(testUsers.create(UserRole.PLAYER));

		open("/ads?date=" + today.plusDays(2));
		find("ad-" + ad.getId());
		waitUntilGone("ad-" + laterAd.getId());

		select("field-level", "İyi");
		click("apply-filter");
		waitForText("empty", "Uygun ilan bulunamadı");
	}

	@Test
	@DisplayName("Kişinin kendi ilanı Tüm ilanlar'da değil, İlanlarım'da durumu ve bekleyen istekleriyle görünür (FR-73)")
	void listsOwnAds() {
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, match));
		AdPosition row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 2);
		testAds.addRequest(row, JoinRequestStatus.PENDING);
		loginAs(ad.getBooking().getPlayer());

		open("/ads");
		waitForText("empty", "Şu an açık ilan yok");
		click("tab-mine");

		waitForText("ad-" + ad.getId(), "Açık");
		waitForText("ad-" + ad.getId(), "1 istek");
		click("tab-requests");
		waitForText("empty", "Henüz istek göndermedin");
	}

	@Test
	@DisplayName("Kişi gönderdiği istekleri durumlarıyla İsteklerim'de görür ve ilanını açar (FR-73)")
	void listsSentRequests() {
		User player = testUsers.create(UserRole.PLAYER);
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, match));
		AdPosition row = testAds.addPosition(ad, PlayerPosition.GOALKEEPER, PlayerLevel.ADVANCED, 1);
		JoinRequest request = testAds.addRequest(row, player, JoinRequestStatus.REJECTED);
		loginAs(player);

		open("/ads?tab=requests");
		waitForText("request-" + request.getId(), "Kaleci");
		waitForText("request-" + request.getId(), "Reddedildi");
		find("request-" + request.getId()).findElement(By.tagName("a")).click();

		waitForAddress("/ads/" + ad.getId());
		waitForText("my-request", "Bu ilana yeniden istek gönderemezsin.");
	}

}
