package com.sahabul.e2e.agent.search;

import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PitchSearchFilterPageTest extends BrowserTestBase {

	private Pitch matchingPitch;
	private Pitch lowRatingPitch;

	@BeforeEach
	void preparePitches() {
		var business = testBusinesses.create();
		matchingPitch = testBusinesses.addPublishedPitch(business, "A Sahası");
		testBusinesses.addReview(matchingPitch, 5);

		var business2 = testBusinesses.create();
		lowRatingPitch = testBusinesses.addPublishedPitch(business2, "B Sahası");
		testBusinesses.addReview(lowRatingPitch, 3);
	}

	@Test
	@DisplayName("Oyuncu sahaları fiyat aralığına ve puana göre filtreler (FR-22)")
	void filtersByPriceAndRating() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches");

		type("field-minPrice", "800");
		type("field-maxPrice", "1000");
		click("minRating-4");
		click("apply-filter");

		find("pitch-" + matchingPitch.getId());
		waitUntilGone("pitch-" + lowRatingPitch.getId());
	}

}
