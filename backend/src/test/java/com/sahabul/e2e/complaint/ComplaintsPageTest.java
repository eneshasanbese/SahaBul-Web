package com.sahabul.e2e.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.ComplaintResult;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.ComplaintRepository;
import com.sahabul.repository.PlayerAdRepository;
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

/** Ekran 24: yöneticinin şikâyetleri listelemesi, reddetmesi ve içeriği kaldırması. */
class ComplaintsPageTest extends BrowserTestBase {

	@Autowired
	private ComplaintRepository complaintRepository;

	@Autowired
	private PlayerAdRepository playerAdRepository;

	private User admin;

	private Business business;

	private Pitch pitch;

	private Review review;

	private ReviewReply reply;

	@BeforeEach
	void saveReview() {
		admin = testUsers.create(UserRole.ADMIN);
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		review = testBusinesses.addReview(pitch, 5);
		reply = testBusinesses.addReply(review, testUsers.create(UserRole.PLAYER), "Katılıyorum.");
	}

	@Test
	@DisplayName("Bekleyen şikâyetler eskiden yeniye listelenir; sayısı menüde de görünür (FR-62, FR-75)")
	void listsPendingComplaints() {
		Complaint first = testComplaints.add(review);
		Complaint second = testComplaints.add(reply);

		openComplaints();

		waitForText("result-count", "2 bekleyen şikâyet");
		waitForText("badge-complaints", "2");
		waitForText("complaint-" + first.getId(), "Yorum");
		waitForText("complaint-" + first.getId(), "Zemin çok iyi.");
		waitForText("complaint-" + first.getId(), "Şikâyet eden: " + first.getReporterName());
		waitForText("complaint-" + second.getId(), "Cevap");
		assertThat(find("list").getText()).containsSubsequence("Zemin çok iyi.", "Katılıyorum.");
	}

	@Test
	@DisplayName("Reddedilen şikâyet bekleyenlerden çıkar; yorum yerinde kalır (FR-63)")
	void rejectsComplaint() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();

		click("complaint-" + complaint.getId());
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
		click("reject");

		waitForText("strip", "Şikâyet reddedildi.");
		waitForText("empty", "Bekleyen şikâyet yok");
		waitUntilGone("badge-complaints");
		click("tab-resolved");
		waitForText("result-count", "1 sonuçlanan şikâyet");
		waitForText("complaint-" + complaint.getId(), "Reddedildi");
		openReviewsAsPlayer();
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
	}

	@Test
	@DisplayName("Yorum kaldırılınca yorumun ve cevaplarının bütün şikâyetleri birlikte kapanır (FR-63)")
	void removesReview() {
		Complaint complaint = testComplaints.add(review);
		testComplaints.add(review);
		testComplaints.add(reply);
		openComplaints();

		click("complaint-" + complaint.getId());
		waitForText("others", "Bu yorum için 1 şikâyet daha bekliyor.");
		click("remove");
		waitForText("confirm-dialog", "Yorum kaldırılsın mı?");
		waitForText("confirm-dialog", "Yorumun ve cevaplarının bekleyen 3 şikâyeti birlikte kapanır.");
		click("confirm");

		waitForText("strip", "Yorum kaldırıldı, 3 şikâyet kapandı.");
		waitForText("empty", "Bekleyen şikâyet yok");
		openReviewsAsPlayer();
		waitForText("empty", "Henüz yorum yok");
	}

	@Test
	@DisplayName("Sonuçlanan şikâyette kaldırılan yorum görünmeye devam eder, yeniden karar verilemez (FR-63)")
	void showsRemovedReview() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();
		click("complaint-" + complaint.getId());
		click("remove");
		click("confirm");
		waitForText("strip", "Yorum kaldırıldı.");

		click("tab-resolved");
		click("complaint-" + complaint.getId());

		waitForText("complaint-dialog", "İçerik kaldırıldı");
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
		find("info-resolved");
		assertHidden("reject");
		assertHidden("remove");
	}

	@Test
	@DisplayName("Cevap kaldırılınca yorum ve yorumun şikâyeti kalır (FR-63)")
	void removesReply() {
		Complaint ofReview = testComplaints.add(review);
		Complaint ofReply = testComplaints.add(reply);
		openComplaints();

		click("complaint-" + ofReply.getId());
		waitForText("reported-reply", "Katılıyorum.");
		// Cevabın yazıldığı yorum
		waitForText("complaint-dialog", "Zemin çok iyi.");
		click("remove");
		waitForText("confirm-dialog", "Yorum ve diğer cevaplar kalır.");
		click("confirm");

		waitForText("strip", "Cevap kaldırıldı.");
		waitUntilGone("complaint-" + ofReply.getId());
		find("complaint-" + ofReview.getId());
		openReviewsAsPlayer();
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
		assertHidden("reply-" + reply.getId());
	}

	@Test
	@DisplayName("Kaldırılan ilanı diğer oyuncular artık açamaz (FR-63)")
	void removesAd() {
		PlayerAd ad = addAd();
		Complaint complaint = testComplaints.add(ad);
		openComplaints();
		// Notsuz ilanın kartında işletme adı ve maç saati yazar
		waitForText("complaint-" + complaint.getId(), business.getName() + ", ");

		click("complaint-" + complaint.getId());
		waitForText("info-ad-owner", ad.getBooking().getPlayer().getFullName());
		click("remove");
		waitForText("confirm-dialog", "İlan kapanır ve cevap bekleyen istekler düşer.");
		click("confirm");
		waitForText("strip", "İlan kaldırıldı.");

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/ads/" + ad.getId());
		waitForText("ad-missing", "Bu ilan artık yok");
	}

	@Test
	@DisplayName("Zaten kapanmış ilan kaldırılırken bunun ne değiştireceği yazar (FR-63)")
	void explainsClosedAd() {
		PlayerAd ad = addAd();
		ad.setStatus(AdStatus.CLOSED);
		ad.setCloseReason(AdCloseReason.OWNER);
		playerAdRepository.save(ad);
		Complaint complaint = testComplaints.add(ad);
		openComplaints();

		click("complaint-" + complaint.getId());
		click("remove");

		waitForText("confirm-dialog", "İlan zaten kapalı.");
	}

	@Test
	@DisplayName("Kaldırmaktan vazgeçilirse şikâyet beklemeye devam eder (FR-63)")
	void cancelsRemoval() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();

		click("complaint-" + complaint.getId());
		click("remove");
		click("cancel");

		waitUntilGone("confirm-dialog");
		find("complaint-" + complaint.getId());
		assertThat(complaintRepository.findById(complaint.getId()).orElseThrow().getResult()).isNull();
	}

	@Test
	@DisplayName("Şikâyetler türe göre süzülür; seçim sekme değişince ve yenileyince kalır (FR-62)")
	void filtersByType() {
		Complaint ofReview = testComplaints.add(review);
		Complaint ofReply = testComplaints.add(reply);
		openComplaints();
		find("complaint-" + ofReview.getId());

		click("type-REPLY");

		waitForText("result-count", "1 şikâyet bulundu");
		find("complaint-" + ofReply.getId());
		assertHidden("complaint-" + ofReview.getId());
		click("tab-resolved");
		waitForText("empty", "Uygun şikâyet bulunamadı");
		driver.navigate().refresh();
		waitForText("empty", "Uygun şikâyet bulunamadı");
		click("tab-pending");
		waitForText("result-count", "1 şikâyet bulundu");
		click("type-ALL");
		waitForText("result-count", "2 bekleyen şikâyet");
	}

	@Test
	@DisplayName("Pencere açıkken başka yönetici karar verdiyse bu yazar ve kart listeden çıkar (FR-63)")
	void explainsResolvedComplaint() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();
		click("complaint-" + complaint.getId());
		find("reject");

		resolve(complaint);
		click("reject");

		waitForText("strip", "Bu şikâyet zaten sonuçlanmış.");
		waitForText("empty", "Bekleyen şikâyet yok");
	}

	@Test
	@DisplayName("Listede bekliyor görünen şikâyet sonuçlanmışsa karar düğmeleri çıkmaz; kapatınca kart kalkar (FR-63)")
	void opensResolvedComplaintFromPending() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();
		find("complaint-" + complaint.getId());

		resolve(complaint);
		click("complaint-" + complaint.getId());

		waitForText("complaint-dialog", "Reddedildi");
		assertHidden("reject");
		closeDialog();
		waitForText("empty", "Bekleyen şikâyet yok");
	}

	@Test
	@DisplayName("Karar kaydedilemezse hata pencerede yazar; pencere kapanınca liste yenilenir")
	void showsErrorInDialog() {
		Complaint complaint = testComplaints.add(review);
		openComplaints();
		click("complaint-" + complaint.getId());
		find("reject");

		complaintRepository.delete(complaint);
		click("reject");

		waitForText("dialog-error", "Yeniden dene.");
		closeDialog();
		waitForText("empty", "Bekleyen şikâyet yok");
	}

	private PlayerAd addAd() {
		Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);
		Booking booking = testBusinesses.addBooking(pitch, match);
		return testAds.addWithForward(booking);
	}

	/** Başka bir yönetici şikâyeti reddeder. */
	private void resolve(Complaint complaint) {
		complaint.setResult(ComplaintResult.REJECTED);
		complaint.setResolvedAt(Instant.now());
		complaintRepository.save(complaint);
	}

	private void openComplaints() {
		loginAs(admin);
		open("/complaints");
	}

	/** Yönetici saha sayfalarını açamaz; yorumlara bir oyuncu bakar. */
	private void openReviewsAsPlayer() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + pitch.getId() + "/reviews");
	}

	private void closeDialog() {
		driver.switchTo().activeElement().sendKeys(Keys.ESCAPE);
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
