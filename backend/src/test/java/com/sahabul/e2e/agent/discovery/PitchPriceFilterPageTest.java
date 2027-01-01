package com.sahabul.e2e.agent.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.repository.PitchRepository;
import com.sahabul.support.BrowserTestBase;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PitchPriceFilterPageTest extends BrowserTestBase {

	@Autowired
	private PitchRepository pitchRepository;

	@Test
	@DisplayName("Fiyat aralığı girilince yalnız fiyatı aralıkta olan saha listelenir (FR-22)")
	void filtersByPrice() {
		Business business = testBusinesses.create();
		Pitch cheap = addPitch(business, "Ucuz Saha", "500");
		Pitch matching = addPitch(business, "Uygun Saha", "1000");
		Pitch expensive = addPitch(business, "Pahalı Saha", "2000");

		open("/pitches");
		type("field-minPrice", "900");
		type("field-maxPrice", "1500");
		click("apply-filter");

		waitForText("result-count", "1 saha bulundu");
		assertThat(find("pitch-" + matching.getId()).getText()).contains("Uygun Saha");
		waitUntilGone("pitch-" + cheap.getId());
		waitUntilGone("pitch-" + expensive.getId());
	}

	/** Dört fiyat da aynı verilir; böylece sonuç güne ve saate bağlı olmaz. */
	private Pitch addPitch(Business business, String name, String price) {
		Pitch pitch = testBusinesses.addPublishedPitch(business, name);
		pitch.setWeekdayDayPrice(new BigDecimal(price));
		pitch.setWeekdayEveningPrice(new BigDecimal(price));
		pitch.setWeekendDayPrice(new BigDecimal(price));
		pitch.setWeekendEveningPrice(new BigDecimal(price));
		return pitchRepository.save(pitch);
	}

}
