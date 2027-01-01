package com.sahabul.e2e.agent.payment;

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

class PaymentLeavePageTest extends BrowserTestBase {

    private final LocalDate tuesday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.TUESDAY));

    private Pitch pitch;

    @BeforeEach
    void preparePitch() {
        pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
    }

    @Test
    @DisplayName("Ödeme sayfasından geri dönülmek istendiğinde çıkış onay penceresi açılır ve onaylandığında saat bırakılır (FR-28)")
    void leavesPaymentPageAndReleasesSlot() {
        loginAs(testUsers.create(UserRole.PLAYER));
        openPitch();
        click("slot-20");
        click("hold");
        find("payment-form");

        click("back");
        waitForText("confirm-dialog", "Ödemeden çıkılsın mı?");
        click("confirm");
        waitForAddress("/pitches/" + pitch.getId());

        openPitch();
        assertThat(find("slot-20").isEnabled()).isTrue();
    }

    private void openPitch() {
        open("/pitches/" + pitch.getId() + "?date=" + tuesday);
    }

}
