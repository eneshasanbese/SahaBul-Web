package com.sahabul.e2e.pitch;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.BrowserTestBase;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 18 ve 19: işletmenin sahaları ve yeni saha. */
class MyPitchesPageTest extends BrowserTestBase {

	@Autowired
	private UserRepository userRepository;

	private Business business;

	@BeforeEach
	void prepareBusiness() {
		business = testBusinesses.create();
	}

	@Test
	@DisplayName("Sahip sahalarını yayın durumlarıyla görür")
	void listsPitchesWithStatus() {
		Pitch published = testBusinesses.addPublishedPitch(business, "A Sahası");
		Pitch unpublished = testBusinesses.addPitch(business, "B Sahası");
		loginAs(business.getOwner());

		open("/my-pitches");

		waitForText("pitch-" + published.getId(), "A Sahası");
		waitForText("pitch-" + published.getId(), "Kapalı saha · 7'ye 7");
		waitForText("pitch-" + published.getId(), "Yayında");
		waitForText("pitch-" + unpublished.getId(), "Yayında değil");
	}

	@Test
	@DisplayName("Sahip saha ekler, saat ve fiyatlarını girip yayına alır; oyuncu sahayı görür (FR-15, FR-16, FR-17)")
	void addsAndPublishesPitch() {
		loginAs(business.getOwner());
		open("/my-pitches");
		waitForText("empty", "Henüz sahan yok");
		click("add-pitch");

		type("field-name", "Merkez Sahası");
		select("field-playersPerSide", "6'ya 6");
		click("field-hasShower");
		click("submit");

		// Yeni sahanın düzenleme sayfası, Çalışma saatleri sekmesiyle açılır
		waitForAddress("/my-pitches/\\d+");
		click("hours-1");
		select("field-openHour", "10:00");
		select("field-closeHour", "02:00");
		waitForText("day-dialog", "Kapanış ertesi gün, salı 02:00.");
		click("field-everyDay");
		click("apply-hours");
		waitForText("hours-7", "10:00–02:00");
		click("submit");
		waitForText("strip", "Değişiklikler kaydedildi.");

		click("tab-prices");
		type("field-weekdayDay", "900");
		type("field-weekdayEvening", "1500");
		type("field-weekendDay", "1200");
		type("field-weekendEvening", "1800");
		select("field-eveningStartHour", "18:00");
		click("submit");
		waitUntilGone("prices-missing");

		click("tab-info");
		waitForText("publish-card", "Fiyatlar ve çalışma saatleri tamam.");
		click("publish");
		waitForText("publish-card", "Oyuncular sahayı görür ve saat ayırabilir.");

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches");
		waitForText("list", "Merkez Sahası");
	}

	@Test
	@DisplayName("Adı ve kaça kaç oynandığı boş olan saha eklenmez")
	void showsErrorsOfEmptyForm() {
		loginAs(business.getOwner());
		open("/my-pitches/new");

		click("submit");

		waitForText("error-name", "Saha adını yaz.");
		waitForText("error-playersPerSide", "Kaça kaç oynandığını seç.");
	}

	@Test
	@DisplayName("Çalışan sahaları görür ama yeni saha ekleyemez (FR-15)")
	void keepsEmployeeFromAddingPitch() {
		Pitch pitch = testBusinesses.addPitch(business);
		loginAs(testBusinesses.hire(business));

		open("/my-pitches");
		find("pitch-" + pitch.getId());
		assertThat(driver.findElements(By.cssSelector("[data-testid='add-pitch']"))).isEmpty();

		open("/my-pitches/new");
		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Sahip askıdaysa çalışan sahaları göremez (FR-70)")
	void hidesPitchesWhenOwnerIsSuspended() {
		Pitch pitch = testBusinesses.addPitch(business);
		User employee = testBusinesses.hire(business);
		User owner = business.getOwner();
		owner.setSuspendedAt(Instant.now());
		userRepository.save(owner);
		loginAs(employee);

		open("/my-pitches");
		waitForText("owner-suspended", "İşletme sahibinin hesabı askıda");

		open("/my-pitches/" + pitch.getId());
		waitForText("owner-suspended", "Saha bilgileri şu an görüntülenemez ve değiştirilemez.");
	}

	@Test
	@DisplayName("Sahip başka işletmenin sahasını açamaz")
	void hidesPitchOfAnotherBusiness() {
		Pitch otherPitch = testBusinesses.addPitch(testBusinesses.create());
		loginAs(business.getOwner());

		open("/my-pitches/" + otherPitch.getId());

		waitForText("pitch-missing", "Saha bulunamadı");
	}

}
