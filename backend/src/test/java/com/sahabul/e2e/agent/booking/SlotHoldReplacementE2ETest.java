package com.sahabul.e2e.agent.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 8: Ödemesi bekleyen saat varken başka saat seçildiğinde eskinin boşalması. */
class SlotHoldReplacementE2ETest extends BrowserTestBase {

	private final LocalDate tuesday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Ödemesi bekleyen saati varken başka saat seçince eskisi hemen boşalır ve yeni saat ayrılır (FR-28)")
	void holdsNewSlotAndReleasesOld() {
		loginAs(testUsers.create(UserRole.PLAYER));
		openPitch();
		click("slot-20");
		click("hold");
		find("payment-form");

		openPitch();
		click("slot-21");
		click("hold");
		find("payment-form");

		openPitch();
		assertThat(find("slot-20").isEnabled()).isTrue();
		assertThat(find("slot-21").isEnabled()).isFalse();
	}

	private void openPitch() {
		open("/pitches/" + pitch.getId() + "?date=" + tuesday);
	}

}
