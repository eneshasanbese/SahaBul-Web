package com.sahabul.e2e.agent.business;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

class BusinessSearchE2ETest extends BrowserTestBase {

	@Autowired
	private BusinessRepository businessRepository;

	private User admin;

	@BeforeEach
	void saveAdmin() {
		admin = testUsers.create(UserRole.ADMIN);
	}

	@Test
	@DisplayName("Onaylı işletmeler işletme adıyla aranır (FR-75)")
	void searchesApprovedBusinesses() {
		Business matching = saveBusiness("Yıldız Halı Saha");
		Business nonMatching = saveBusiness("Anadolu Halı Saha");

		loginAs(admin);
		open("/businesses");

		click("tab-approved");
		type("search", "yıldız");

		waitForText("result-count", "1 işletme bulundu");
		find("business-" + matching.getId());
		assertHidden("business-" + nonMatching.getId());
	}

	private Business saveBusiness(String name) {
		Business business = testBusinesses.create(BusinessStatus.APPROVED);
		business.setName(name);
		return businessRepository.save(business);
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
