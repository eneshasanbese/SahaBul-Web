package com.sahabul.e2e.ad;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 14: ilan sahibinin gördükleri. */
class MyAdPageTest extends BrowserTestBase {

	private final Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);

	@Autowired
	private JoinRequestRepository joinRequestRepository;

	private PlayerAd ad;

	/** İlanın tek satırı; bir kişi aranır. */
	private AdPosition forward;

	@BeforeEach
	void prepareAd() {
		ad = testAds.add(testBusinesses.addBooking(testBusinesses.addPublishedPitch(testBusinesses.create()), match));
		forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 1);
	}

	@Test
	@DisplayName("İlan sahibi isteği kabul eder; oyuncunun telefonunu görür, ilan dolar ve dolu satıra başkası kabul edilemez (FR-52, FR-53, FR-55)")
	void acceptsRequest() {
		JoinRequest first = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		JoinRequest second = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		openAsOwner();
		waitForText("incoming-" + first.getId(), "Forvet · Orta için istek");

		click("accept-" + first.getId());

		waitForText("participant-" + first.getId(), first.getPlayer().getFullName());
		waitForText("participant-" + first.getId(), "+90 500");
		waitForText("status", "Doldu");
		waitForText("position-" + forward.getId(), "1/1");
		waitForText("incoming-" + second.getId(), "Bu satır dolu.");
		assertThat(find("accept-" + second.getId()).isEnabled()).isFalse();
		assertThat(find("reject-" + second.getId()).isEnabled()).isTrue();
	}

	@Test
	@DisplayName("İlan sahibi isteği reddeder; istek listeden kalkar (FR-52)")
	void rejectsRequest() {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		openAsOwner();

		click("reject-" + request.getId());

		waitForText("no-requests", "Cevap bekleyen istek yok.");
		assertThat(joinRequestRepository.findById(request.getId()).orElseThrow().getStatus())
			.isEqualTo(JoinRequestStatus.REJECTED);
	}

	@Test
	@DisplayName("Oyuncu isteğini bu sırada geri çektiyse kabul edilmez ve nedeni yazılır (FR-52)")
	void explainsWithdrawnRequest() {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		openAsOwner();
		find("accept-" + request.getId());

		request.setStatus(JoinRequestStatus.WITHDRAWN);
		joinRequestRepository.save(request);
		click("accept-" + request.getId());

		waitForText("strip", "Bu istek artık cevap beklemiyor.");
		waitUntilGone("incoming-" + request.getId());
	}

	@Test
	@DisplayName("İlan sahibi kabul ettiği oyuncuyu çıkarır; yeri boşalır (FR-72)")
	void removesParticipant() {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		openAsOwner();
		waitForText("position-" + forward.getId(), "1/1");

		click("remove-" + request.getId());
		waitForText("confirm-dialog", request.getPlayer().getFullName() + " çıkarılsın mı?");
		click("confirm");

		waitUntilGone("participant-" + request.getId());
		waitForText("position-" + forward.getId(), "0/1");
	}

	@Test
	@DisplayName("İlan sahibi ilanı kapatır; kabul ettiği oyuncunun telefonu görünür kalır ama oyuncu çıkarılamaz (FR-55, FR-72)")
	void closesAd() {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		openAsOwner();

		click("close-ad");
		waitForText("confirm-dialog", "Bekleyen istekler düşer");
		click("confirm");

		waitForText("ad-state", "İlanı kapattın.");
		waitForText("status", "Kapandı");
		waitForText("participant-" + request.getId(), "+90 500");
		waitUntilGone("remove-" + request.getId());
		waitUntilGone("close-ad");
	}

	private void openAsOwner() {
		loginAs(ad.getBooking().getPlayer());
		open("/ads/" + ad.getId());
	}

}
