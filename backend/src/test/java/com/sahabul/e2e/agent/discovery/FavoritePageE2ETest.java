package com.sahabul.e2e.agent.discovery;

import static org.awaitility.Awaitility.await;

import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.FavoriteRepository;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class FavoritePageE2ETest extends BrowserTestBase {

	@Autowired
	private FavoriteRepository favoriteRepository;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Oyuncu sahayı favorilerine ekler, çıkarır ve favorilerini listeler (FR-24)")
	void addsAndRemovesFavorite() {
		User player = testUsers.create(UserRole.PLAYER);
		loginAs(player);
		open("/pitches");
		click("tab-favorites");
		waitForText("empty", "Henüz favori sahan yok");

		open("/pitches/" + pitch.getId());
		click("favorite");
		// Kalp, kayıt bitmeden değişir; sayfadan ayrılmadan önce kayıt beklenir
		await().until(() -> favoriteRepository.existsByUserIdAndPitchId(player.getId(), pitch.getId()));

		open("/pitches");
		click("tab-favorites");
		find("pitch-" + pitch.getId());

		click("remove-favorite-" + pitch.getId());
		waitForText("empty", "Henüz favori sahan yok");
		await().until(() -> !favoriteRepository.existsByUserIdAndPitchId(player.getId(), pitch.getId()));
	}

}
