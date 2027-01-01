package com.sahabul.e2e.agent.discovery;

import static org.awaitility.Awaitility.await;

import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.FavoriteRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class FavoritePitchHiddenE2ETest extends BrowserTestBase {

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private PitchRepository pitchRepository;

    private Pitch pitch;
    private User player;

    @BeforeEach
    void prepare() {
        pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
        player = testUsers.create(UserRole.PLAYER);
    }

    @Test
    @DisplayName("Yayından kalkan favori saha listede soluk görünür, açılmaz ve çıkarılabilir (FR-24)")
    void hiddenFavoritePitchShowsMutedAndCanBeRemoved() {
        loginAs(player);
        open("/pitches/" + pitch.getId());
        click("favorite");
        await().until(() -> favoriteRepository.existsByUserIdAndPitchId(player.getId(), pitch.getId()));

        pitch.setPublished(false);
        pitchRepository.save(pitch);

        open("/pitches");
        click("tab-favorites");

        find("pitch-" + pitch.getId());
        waitForText("pitch-" + pitch.getId(), "Şu an yayında değil");

        click("remove-favorite-" + pitch.getId());
        waitForText("empty", "Henüz favori sahan yok");
        await().until(() -> !favoriteRepository.existsByUserIdAndPitchId(player.getId(), pitch.getId()));
    }

}
