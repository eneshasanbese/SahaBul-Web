package com.sahabul.e2e.layout;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Kaydırma çubuğu yalnız uzun sayfada görünür; çıkıp kaybolması sayfayı sağa sola oynatmamalıdır. */
class ScrollbarPageTest extends BrowserTestBase {

	private Pitch pitch;

	@BeforeEach
	void savePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Kısa sayfadan uzun sayfaya geçince menü yerinden oynamaz")
	void menuStaysWhenPageChanges() {
		open("/pitches");
		find("pitch-" + pitch.getId());
		assertThat(hasScrollbar()).isFalse();
		int before = menuPosition();

		click("pitch-" + pitch.getId());
		find("prices");

		assertThat(hasScrollbar()).isTrue();
		assertThat(menuPosition()).isEqualTo(before);
	}

	@Test
	@DisplayName("Uzun sayfada pencere açılınca arkadaki sayfa yerinden oynamaz")
	void pageStaysWhenDialogOpens() {
		open("/pitches/" + pitch.getId());
		click("day-" + LocalDate.now(TurkeyTime.ZONE).plusDays(1));
		click("slot-20");
		find("selection");
		assertThat(hasScrollbar()).isTrue();
		int before = menuPosition();

		// Girişsiz kişi saati ayırmak isteyince giriş penceresi açılır
		click("hold");
		find("dialog-login");

		assertThat(hasScrollbar()).isFalse();
		assertThat(menuPosition()).isEqualTo(before);
	}

	/** Menünün soldan uzaklığı, piksel. */
	private int menuPosition() {
		return find("menu-pitches").getLocation().getX();
	}

	/** Çubuk görünüyorsa sayfaya kalan genişlik pencereninkinden azdır. */
	private boolean hasScrollbar() {
		return (boolean) driver.executeScript("return document.documentElement.clientWidth < window.innerWidth");
	}

}
