package com.sahabul.e2e.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Business;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.ComplaintRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 9 ve 14: yorumu, cevabı ve ilanı bayrağından şikâyet etme. */
class ComplaintFlagPageTest extends BrowserTestBase {

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private PlayerAdRepository playerAdRepository;

	@Autowired
	private UserRepository userRepository;

	private Business business;

	private Pitch pitch;

	private Review review;

	private ReviewReply businessReply;

	private User player;

	@BeforeEach
	void saveReview() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		review = testBusinesses.addReview(pitch, 5);
		businessReply = testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");
		player = testUsers.create(UserRole.PLAYER);
	}

	// Yorum ve cevap

	@Test
	@DisplayName("Oyuncu neden seçip yorumu şikâyet eder; bayrak dolar ve yeniden şikâyet edemez (FR-62)")
	void complainsAboutReview() {
		loginAs(player);
		openReviews();

		click("complain-review-" + review.getId());
		click("submit");
		waitForText("error-reason", "Bir neden seç.");
		click("field-reason-MISLEADING");
		type("field-description", "Bu sahada hiç oynamamış.");
		click("submit");

		waitUntilGone("complain-dialog");
		find("complained-review-" + review.getId());
		assertHidden("complain-review-" + review.getId());
		openReviews();
		find("complained-review-" + review.getId());
		Complaint complaint = complaintRepository.findAll().getFirst();
		assertThat(complaint.getReason()).isEqualTo(ComplaintReason.MISLEADING);
		assertThat(complaint.getDescription()).isEqualTo("Bu sahada hiç oynamamış.");
	}

	@Test
	@DisplayName("Oyuncu işletmenin cevabını şikâyet eder; yalnız o cevabın bayrağı dolar (FR-62)")
	void complainsAboutReply() {
		loginAs(player);
		openReviews();

		click("complain-reply-" + businessReply.getId());
		click("field-reason-SPAM");
		click("submit");

		find("complained-reply-" + businessReply.getId());
		find("complain-review-" + review.getId());
	}

	@Test
	@DisplayName("Kişi kendi yorumunu, giriş yapmamış kişi hiçbir yorumu şikâyet edemez (FR-62)")
	void hidesFlagFromAuthorAndGuest() {
		openReviews();
		find("review-" + review.getId());
		assertHidden("complain-review-" + review.getId());
		assertHidden("complain-reply-" + businessReply.getId());

		loginAs(review.getBooking().getPlayer());
		openReviews();
		find("complain-reply-" + businessReply.getId());
		assertHidden("complain-review-" + review.getId());
	}

	@Test
	@DisplayName("Sahip ve çalışan yorumu şikâyet edebilir, kendi işletmesinin cevabını edemez (FR-62)")
	void hidesFlagOfBusinessReplyFromStaff() {
		loginAs(business.getOwner());
		openReviews();
		find("complain-review-" + review.getId());
		assertHidden("complain-reply-" + businessReply.getId());

		loginAs(testBusinesses.hire(business));
		openReviews();
		find("complain-review-" + review.getId());
		assertHidden("complain-reply-" + businessReply.getId());
	}

	@Test
	@DisplayName("Şikâyet edilirken yorum kaldırıldıysa nedeni yazar ve yorum listeden çıkar (FR-62, FR-63)")
	void explainsRemovedReview() {
		loginAs(player);
		openReviews();
		click("complain-review-" + review.getId());
		click("field-reason-SPAM");

		review.setRemovedAt(Instant.now());
		reviewRepository.save(review);
		click("submit");

		waitForText("strip", "İçerik kaldırıldığı için şikâyet edilemez.");
		waitForText("empty", "Henüz yorum yok");
	}

	@Test
	@DisplayName("Çalışan şikâyet ederken sahibin hesabı askıya alındıysa yorumların yerinde bu yazar (FR-70)")
	void explainsSuspendedOwner() {
		loginAs(testBusinesses.hire(business));
		openReviews();
		click("complain-review-" + review.getId());
		click("field-reason-SPAM");

		business.getOwner().setSuspendedAt(Instant.now());
		userRepository.save(business.getOwner());
		click("submit");

		waitUntilGone("complain-dialog");
		find("owner-suspended");
		assertHidden("strip");
	}

	@Test
	@DisplayName("Şikâyetin cevabı gelmezse hata yazar; pencere kapanınca kaydedilmiş şikâyetin bayrağı dolar (FR-62)")
	void refreshesAfterLostAnswer() {
		loginAs(player);
		openReviews();
		click("complain-review-" + review.getId());
		click("field-reason-SPAM");
		// İstek backend'e ulaşır ama cevabı gelirken bağlantı kopar
		driver.executeScript("""
				const send = window.fetch
				window.fetch = async (path, options) => {
					const answer = await send(path, options)
					if (path.endsWith('/complaints')) throw new TypeError('bağlantı koptu')
					return answer
				}
				""");

		click("submit");
		waitForText("dialog-error", "Bağlantı kurulamadı.");
		driver.switchTo().activeElement().sendKeys(Keys.ESCAPE);

		waitUntilGone("complain-dialog");
		find("complained-review-" + review.getId());
	}

	// İlan

	@Test
	@DisplayName("Oyuncu ilanı şikâyet eder; bayrak dolar ama ilana istek göndermeye devam edebilir (FR-62)")
	void complainsAboutAd() {
		AdPosition forward = addAd();
		loginAs(player);
		openAd(forward.getAd());

		click("complain-ad");
		click("field-reason-OTHER");
		click("submit");

		find("complained-ad");
		openAd(forward.getAd());
		find("complained-ad");
		click("position-" + forward.getId());
		click("send-request");
		waitForText("my-request", "Cevap bekliyor");
	}

	@Test
	@DisplayName("İlan sahibi kendi ilanını şikâyet edemez (FR-62)")
	void hidesFlagOfOwnAd() {
		PlayerAd ad = addAd().getAd();
		loginAs(ad.getBooking().getPlayer());

		openAd(ad);

		find("ad-detail");
		assertHidden("complain-ad");
	}

	@Test
	@DisplayName("Şikâyet edilirken ilan kaldırıldıysa isteği olan oyuncuya nedeni yazar, diğerine ilan kapanır (FR-63)")
	void explainsRemovedAd() {
		AdPosition forward = addAd();
		PlayerAd ad = forward.getAd();
		testAds.addRequest(forward, player, JoinRequestStatus.ACCEPTED);
		loginAs(player);
		openAd(ad);
		click("complain-ad");
		click("field-reason-SPAM");
		setStatus(ad, AdStatus.CLOSED);
		click("submit");
		waitForText("strip", "İlan kaldırıldığı için şikâyet edilemez.");
		find("ad-detail");

		setStatus(ad, AdStatus.OPEN);
		loginAs(testUsers.create(UserRole.PLAYER));
		openAd(ad);
		click("complain-ad");
		click("field-reason-SPAM");
		setStatus(ad, AdStatus.CLOSED);
		click("submit");
		waitForText("ad-missing", "Bu ilan artık yok");
		assertHidden("strip");
	}

	/** İki gün sonraki maça, iki forvet arayan ilan. */
	private AdPosition addAd() {
		Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, match));
		return testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 2);
	}

	/** Kapanan ilanı yönetici kaldırmıştır. */
	private void setStatus(PlayerAd ad, AdStatus status) {
		ad.setStatus(status);
		ad.setCloseReason(status == AdStatus.CLOSED ? AdCloseReason.REMOVED : null);
		playerAdRepository.save(ad);
	}

	private void openReviews() {
		open("/pitches/" + pitch.getId() + "/reviews");
	}

	private void openAd(PlayerAd ad) {
		open("/ads/" + ad.getId());
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
