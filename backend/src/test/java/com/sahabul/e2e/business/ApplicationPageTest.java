package com.sahabul.e2e.business;

import com.sahabul.entity.Business;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 22: yöneticinin işletme başvurularını sonuçlandırması. */
class ApplicationPageTest extends BrowserTestBase {

	private Business business;

	@BeforeEach
	void openApplications() {
		business = testBusinesses.create(BusinessStatus.PENDING);
		loginAs(testUsers.create(UserRole.ADMIN));
		open("/businesses");
		waitForText("badge-businesses", "1");
	}

	@Test
	@DisplayName("Yönetici başvuruyu onaylar; sahibi artık takvimi açabilir (FR-12, FR-75)")
	void approves() {
		click("business-" + business.getId());
		click("approve");
		click("confirm");
		waitForText("strip", "Örnek Halı Saha onaylandı.");
		waitForText("empty", "Bekleyen başvuru yok");
		waitUntilGone("badge-businesses");
		click("tab-approved");
		find("business-" + business.getId());

		loginAs(business.getOwner());
		open("/calendar");
		waitForText("empty", "saha");
		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Yönetici başvuruyu yalnız gerekçe yazarak reddeder; sahibi takvimi açamaz (FR-12, FR-75)")
	void rejects() {
		click("business-" + business.getId());
		click("reject");
		click("confirm");
		waitForText("error-reason", "Gerekçeyi yaz.");
		type("field-reason", "Açık adres eksik.");
		click("confirm");
		waitForText("strip", "Örnek Halı Saha reddedildi.");
		waitUntilGone("badge-businesses");
		click("tab-rejected");
		click("business-" + business.getId());
		waitForText("info-rejectionReason", "Açık adres eksik.");

		loginAs(business.getOwner());
		open("/calendar");
		waitForAddress("/business");
	}

}
