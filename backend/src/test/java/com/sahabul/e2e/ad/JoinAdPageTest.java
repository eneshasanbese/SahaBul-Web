package com.sahabul.e2e.ad;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 14: ilana katılmak isteyen oyuncunun gördükleri. */
class JoinAdPageTest extends BrowserTestBase {

	private final Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);

	@Autowired
	private PlayerAdRepository playerAdRepository;

	@Autowired
	private JoinRequestRepository joinRequestRepository;

	private PlayerAd ad;

	private AdPosition forward;

	private User player;

	@BeforeEach
	void prepareAd() {
		ad = testAds.add(testBusinesses.addBooking(testBusinesses.addPublishedPitch(testBusinesses.create()), match));
		forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		player = testUsers.create(UserRole.PLAYER);
	}

	@Test
	@DisplayName("Oyuncu satır seçip istek gönderir; kabul edilmeden ilan sahibinin telefonunu görmez (FR-51, FR-53)")
	void sendsRequest() {
		loginAs(player);
		openAd();
		waitForText("info-owner", ad.getBooking().getPlayer().getFullName());

		click("position-" + forward.getId());
		waitForText("selection", "Forvet · İyi");
		waitForText("selection", "kişi başı 150 TL");
		click("send-request");

		waitForText("my-request", "Cevap bekliyor");
		waitUntilGone("selection");
		waitUntilGone("owner");
		assertThat(joinRequestRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Oyuncu cevaplanmamış isteğini onaylayarak geri çeker; aynı ilana yeniden istek gönderemez (FR-51)")
	void withdrawsRequest() {
		testAds.addRequest(forward, player, JoinRequestStatus.PENDING);
		loginAs(player);
		openAd();

		click("withdraw");
		waitForText("confirm-dialog", "Bu ilana yeniden istek gönderemezsin.");
		click("confirm");

		waitForText("my-request", "Geri çektin");
		waitUntilGone("withdraw");
		// Satır artık seçilemez
		assertThat(find("position-" + forward.getId()).getTagName()).isNotEqualTo("button");
	}

	@Test
	@DisplayName("Kabul edilen oyuncu ilan sahibinin telefonunu görür; vazgeçince telefon kalkar (FR-53, FR-54)")
	void leavesMatch() {
		testAds.addRequest(forward, player, JoinRequestStatus.ACCEPTED);
		loginAs(player);
		openAd();
		waitForText("my-request", "Forvet · İyi olarak maça katılıyorsun.");
		waitForText("owner", "+90 500");

		click("leave");
		click("confirm");

		waitForText("my-request", "Vazgeçtin");
		waitUntilGone("owner");
	}

	@Test
	@DisplayName("İstek gönderilirken satır dolduysa istek gitmez, nedeni yazılır ve satır dolu görünür (FR-51)")
	void explainsFilledPosition() {
		AdPosition keeper = testAds.addPosition(ad, PlayerPosition.GOALKEEPER, PlayerLevel.BEGINNER, 1);
		loginAs(player);
		openAd();
		click("position-" + forward.getId());

		testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		click("send-request");

		waitForText("send-error", "Bu yer az önce doldu. Başka bir satır seç.");
		waitForText("position-" + forward.getId(), "Doldu");
		click("position-" + keeper.getId());
		waitForText("selection", "Kaleci · Başlangıç");
	}

	@Test
	@DisplayName("Kapanmış ilanı, isteği olmayan oyuncu göremez (FR-55)")
	void hidesClosedAd() {
		ad.setStatus(AdStatus.CLOSED);
		ad.setCloseReason(AdCloseReason.OWNER);
		playerAdRepository.save(ad);
		loginAs(player);

		openAd();

		waitForText("ad-missing", "Bu ilan artık yok");
	}

	private void openAd() {
		open("/ads/" + ad.getId());
	}

}
