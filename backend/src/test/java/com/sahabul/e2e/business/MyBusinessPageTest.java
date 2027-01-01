package com.sahabul.e2e.business;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 16: sahibin başvurusu ve işletme bilgileri. */
class MyBusinessPageTest extends BrowserTestBase {

	@Autowired
	private BusinessRepository businessRepository;

	@Test
	@DisplayName("Sahip başvurur; başvurusu incelenirken bilgilerini görür ama değiştiremez (FR-11, FR-12)")
	void applies() {
		loginAs(testUsers.create(UserRole.OWNER));
		open("/business");

		type("field-name", "Merkez Halı Saha");
		click("phoneType-landline");
		type("field-phone", "2160000000");
		select("field-provinceId", "İstanbul");
		select("field-districtId", "Kadıköy");
		type("field-address", "Örnek Mah. 1. Sok. No: 1");
		type("field-taxNumber", "1234567890");
		click("submit");

		waitForText("application-status", "İnceleniyor");
		waitForText("info-name", "Merkez Halı Saha");
		waitForText("info-phone", "+90 216 000 00 00");
		waitForText("info-place", "İstanbul / Kadıköy");
		waitForText("info-taxNumber", "1234567890");
		waitUntilGone("business-form");
	}

	@Test
	@DisplayName("Boş başvuru gönderilmez, her alanın hatası yazılır (FR-11)")
	void showsErrorsOfEmptyForm() {
		loginAs(testUsers.create(UserRole.OWNER));
		open("/business");

		click("submit");

		waitForText("error-name", "İşletme adını yaz.");
		waitForText("error-phone", "Cep telefonu 5 ile başlar ve 10 hanedir.");
		waitForText("error-districtId", "İl ve ilçe seç.");
		waitForText("error-address", "Açık adresi yaz.");
		waitForText("error-taxNumber", "Vergi numarasını yaz.");
	}

	@Test
	@DisplayName("Başka başvurunun vergi numarasıyla başvurulamaz (FR-11)")
	void rejectsUsedTaxNumber() {
		String usedNumber = testBusinesses.create().getTaxNumber();
		loginAs(testUsers.create(UserRole.OWNER));
		open("/business");

		type("field-name", "Merkez Halı Saha");
		type("field-phone", "5000000000");
		select("field-provinceId", "İstanbul");
		select("field-districtId", "Kadıköy");
		type("field-address", "Örnek Mah. 1. Sok. No: 1");
		type("field-taxNumber", usedNumber);
		click("submit");

		waitForText("error-taxNumber", "Bu vergi numarasıyla başvuru yapılmış.");
	}

	@Test
	@DisplayName("Reddedilen sahip gerekçeyi görür, başvurusunu düzeltip yeniden gönderir (FR-12)")
	void sendsRejectedApplicationAgain() {
		loginAs(testBusinesses.create(BusinessStatus.REJECTED).getOwner());
		open("/business");
		waitForText("application-status", "Açık adres eksik.");

		// Form son gönderilen bilgilerle dolu gelir; yalnız adresin sonuna ekleme yapılır
		type("field-address", ", Kat 2");
		click("submit");

		waitForText("application-status", "İnceleniyor");
		waitForText("info-address", "Örnek Mah. 1. Sok. No: 1, Kat 2");
	}

	@Test
	@DisplayName("Sayfa açıkken başvuru onaylandıysa form yerine Takvim açılır (FR-12)")
	void opensCalendarAfterApproval() {
		Business business = testBusinesses.create(BusinessStatus.REJECTED);
		loginAs(business.getOwner());
		open("/business");
		find("business-form");
		business.setStatus(BusinessStatus.APPROVED);
		business.setRejectionReason(null);
		businessRepository.save(business);

		click("submit");

		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Onaylı sahip bilgilerini yeniden onay almadan değiştirir; vergi numarasını değiştiremez (FR-68)")
	void updatesApprovedBusiness() {
		loginAs(testBusinesses.create().getOwner());
		open("/account/business");
		assertThat(find("field-taxNumber").isEnabled()).isFalse();

		type("field-name", " Merkez");
		click("submit");
		waitForText("strip", "Değişiklikler kaydedildi.");

		open("/account/business");
		assertThat(find("field-name").getAttribute("value")).isEqualTo("Örnek Halı Saha Merkez");
	}

	@Test
	@DisplayName("Kaydedilmemiş değişiklik varken sayfadan çıkmadan önce sorulur")
	void asksBeforeLeavingUnsavedChanges() {
		loginAs(testBusinesses.create().getOwner());
		open("/account/business");
		type("field-name", " Merkez");

		click("menu-calendar");
		waitForText("confirm-dialog", "Kaydetmeden çıkılsın mı?");
		click("cancel");
		waitForAddress("/account/business");

		click("menu-calendar");
		click("confirm");
		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Oyuncu işletme başvurusu sayfasını açamaz (FR-10)")
	void keepsPlayerOut() {
		loginAs(testUsers.create(UserRole.PLAYER));

		open("/business");

		waitForAddress("/pitches");
	}

}
