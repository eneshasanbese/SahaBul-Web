package com.sahabul.e2e.pitch;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 19, Fiyatlar sekmesi: dört fiyat ve akşamın başlangıcı. */
class PitchPricesPageTest extends BrowserTestBase {

	private Business business;

	@BeforeEach
	void prepareBusiness() {
		business = testBusinesses.create();
	}

	@Test
	@DisplayName("Sahip fiyatı değiştirir, yeni fiyat kaydedilir (FR-17)")
	void updatesPrice() {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		loginAs(business.getOwner());
		openPrices(pitch);

		// Hazırlanan 900 TL'nin sonuna yazılır
		type("field-weekdayDay", ",50");
		select("field-eveningStartHour", "19:00");
		click("submit");
		waitForText("strip", "Değişiklikler kaydedildi.");

		openPrices(pitch);
		assertThat(find("field-weekdayDay").getAttribute("value")).isEqualTo("900,50");
		assertThat(find("field-eveningStartHour").getAttribute("value")).isEqualTo("19");
	}

	@Test
	@DisplayName("Eksik veya 0 olan fiyat kaydedilmez, hatası yazılır (FR-17)")
	void showsPriceErrors() {
		Pitch pitch = testBusinesses.addPitch(business);
		loginAs(business.getOwner());
		openPrices(pitch);
		waitForText("prices-missing", "Fiyatlar tamamlanmadan");

		type("field-weekendDay", "0");
		click("submit");
		waitForText("error-weekday", "Gündüz ve akşam fiyatını yaz.");
		waitForText("error-weekend", "Akşam fiyatını yaz.");
		waitForText("error-eveningStartHour", "Bir saat seç.");

		type("field-weekendEvening", "1800");
		click("submit");
		waitForText("error-weekend", "Fiyat 0'dan büyük olmalı.");
	}

	private void openPrices(Pitch pitch) {
		open("/my-pitches/" + pitch.getId() + "?tab=prices");
	}

}
