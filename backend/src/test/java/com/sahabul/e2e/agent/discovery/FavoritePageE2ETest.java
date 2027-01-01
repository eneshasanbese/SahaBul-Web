package com.sahabul.e2e.agent.discovery;

import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FavoritePageE2ETest extends BrowserTestBase {

    private Pitch pitch;

    @BeforeEach
    void preparePitch() {
        pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
    }

    @Test
    @DisplayName("Oyuncu sahayı favorilerine ekler, çıkarır ve favorilerini listeler (FR-24)")
    void addsAndRemovesFavorite() {
        loginAs(testUsers.create(UserRole.PLAYER));
        open("/pitches");
        click("tab-favorites");
        waitForText("empty", "Henüz favori sahan yok");

        open("/pitches/" + pitch.getId());
        click("favorite");

        open("/pitches");
        click("tab-favorites");
        find("pitch-" + pitch.getId());

        click("remove-favorite-" + pitch.getId());
        waitForText("empty", "Henüz favori sahan yok");
    }

}
