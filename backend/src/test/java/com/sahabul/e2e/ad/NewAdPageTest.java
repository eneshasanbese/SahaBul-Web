package com.sahabul.e2e.ad;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.PlayerAd;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 15: rezervasyona ilan açma. */
class NewAdPageTest extends BrowserTestBase {

	private final Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);

	@Autowired
	private PlayerAdRepository playerAdRepository;

	private Booking booking;

	@BeforeEach
	void prepareBooking() {
		booking = testBusinesses.addPaidBooking(testBusinesses.addPublishedPitch(testBusinesses.create()), match);
		loginAs(booking.getPlayer());
	}

	@Test
	@DisplayName("Oyuncu rezervasyonundan iki satırlı ilan açar; ilan rezervasyonun ayrıntısında görünür (FR-48, FR-49)")
	void opensAd() {
		open("/bookings/" + booking.getId());
		click("new-ad");
		select("field-position-1", "Kaleci");
		type("field-count-1", "1");
		type("field-fee-1", "0");
		click("add-row");
		select("field-position-2", "Forvet");
		type("field-count-2", "2");
		click("level-2-ADVANCED");
		type("field-fee-2", "150");
		type("field-note", "Maçtan önce sahada olalım.");
		click("submit");

		waitForText("status", "Açık");
		waitForText("info-note", "Maçtan önce sahada olalım.");
		waitForText("ad-detail", "Orta · Ücretsiz");
		waitForText("ad-detail", "İyi · kişi başı 150 TL");
		waitForText("no-requests", "Henüz istek yok.");

		// Geri basınca forma değil rezervasyona dönülür
		click("back");
		waitForText("open-ad", "Açık · 3 yer");
		waitUntilGone("new-ad");
	}

	@Test
	@DisplayName("Eksik veya hatalı satırla ilan açılmaz, alanların hatası yazılır (FR-48)")
	void showsRowErrors() {
		open("/bookings/" + booking.getId() + "/new-ad");

		click("submit");
		waitForText("error-player-1", "Mevki seç ve kaç kişi aradığını yaz.");
		waitForText("error-fee-1", "Ücreti yaz. Ücretsizse 0 yaz.");

		select("field-position-1", "Defans");
		type("field-count-1", "11");
		click("submit");
		waitForText("error-player-1", "Kişi sayısı 1 ile 10 arasında olmalı.");
		assertThat(playerAdRepository.count()).isZero();
	}

	@Test
	@DisplayName("İlanda en çok 5 satır olur; silinen satırın yeri yeniden açılır (FR-48)")
	void limitsRows() {
		open("/bookings/" + booking.getId() + "/new-ad");
		for (int count = 2; count <= 5; count++) {
			click("add-row");
		}
		find("field-position-5");
		waitUntilGone("add-row");

		click("remove-row-1");

		waitUntilGone("field-position-1");
		find("add-row");
	}

	@Test
	@DisplayName("Rezervasyonun zaten açık ilanı varsa ikinci ilan açılmaz, açık olan gösterilir (FR-48)")
	void showsExistingAd() {
		open("/bookings/" + booking.getId() + "/new-ad");
		select("field-position-1", "Kaleci");
		type("field-count-1", "1");
		type("field-fee-1", "0");

		PlayerAd existing = testAds.addWithForward(booking);
		click("submit");

		waitForAddress("/ads/" + existing.getId());
		assertThat(playerAdRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Yazılan ilan yayınlanmadan çıkılırken sorulur")
	void asksBeforeLeaving() {
		open("/bookings/" + booking.getId());
		click("new-ad");
		type("field-note", "Kaleci arıyoruz.");

		click("back");
		waitForText("confirm-dialog", "Yazdığın bilgiler silinir.");
		click("confirm");

		waitForAddress("/bookings/" + booking.getId());
	}

}
