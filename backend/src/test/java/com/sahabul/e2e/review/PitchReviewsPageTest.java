package com.sahabul.e2e.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.support.BrowserTestBase;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 9: sahanın yorumları ve cevap yazma. */
class PitchReviewsPageTest extends BrowserTestBase {

	@Autowired
	private ReviewRepository reviewRepository;

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@Test
	@DisplayName("Giriş yapmamış kişi saha sayfasından bütün yorumları açar ve okur, cevap yazamaz (FR-09, FR-46)")
	void guestReadsReviews() {
		Review review = testBusinesses.addReview(pitch, 5);
		testBusinesses.addReview(pitch, 4);
		ReviewReply reply = testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");

		open("/pitches/" + pitch.getId());
		click("all-reviews");

		waitForAddress("/pitches/" + pitch.getId() + "/reviews");
		waitForText("rating-summary", "4,5");
		waitForText("rating-summary", business.getName() + " · A Sahası");
		waitForText("rating-summary", "2 yorum");
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
		waitForText("reply-" + reply.getId(), "İşletme");
		assertNoReplyButton(review);
	}

	@Test
	@DisplayName("Oyuncu yoruma cevap yazar; cevap kendi adıyla yorumun altına eklenir (FR-47)")
	void playerReplies() {
		Review review = testBusinesses.addReview(pitch, 5);
		User player = testUsers.create(UserRole.PLAYER);
		loginAs(player);
		openReviews();

		click("write-reply-" + review.getId());
		waitForText("quote", "Zemin çok iyi.");
		click("submit");
		waitForText("error-text", "Cevabını yaz.");
		type("field-text", "Katılıyorum.");
		click("submit");

		waitUntilGone("reply-dialog");
		waitForText("review-" + review.getId(), "Katılıyorum.");
		waitForText("review-" + review.getId(), player.getFullName());
		openReviews();
		waitForText("review-" + review.getId(), "Katılıyorum.");
	}

	@Test
	@DisplayName("Sahip saha düzenlemeden yorumları açıp cevap yazar; cevap işletme adıyla görünür (FR-47)")
	void ownerReplies() {
		Review review = testBusinesses.addReview(pitch, 5);
		loginAs(business.getOwner());
		open("/my-pitches/" + pitch.getId());
		click("reviews");

		click("write-reply-" + review.getId());
		waitForText("reply-dialog", "Cevabın, işletme adıyla");
		type("field-text", "Yine bekleriz.");
		click("submit");

		waitForText("review-" + review.getId(), "Yine bekleriz.");
		waitForText("review-" + review.getId(), business.getName());
	}

	@Test
	@DisplayName("Çalışan yorumları okur ama cevap yazamaz (FR-47)")
	void employeeCannotReply() {
		Review review = testBusinesses.addReview(pitch, 5);
		loginAs(testBusinesses.hire(business));

		openReviews();

		waitForText("review-" + review.getId(), "Zemin çok iyi.");
		assertNoReplyButton(review);
	}

	@Test
	@DisplayName("Cevap yazılırken yorum kaldırıldıysa cevap kaydedilmez, nedeni yazılır ve yorum listeden çıkar (FR-63)")
	void explainsRemovedReview() {
		Review review = testBusinesses.addReview(pitch, 5);
		loginAs(testUsers.create(UserRole.PLAYER));
		openReviews();
		click("write-reply-" + review.getId());
		type("field-text", "Katılıyorum.");

		review.setRemovedAt(Instant.now());
		reviewRepository.save(review);
		click("submit");

		waitForText("strip", "Yorum kaldırıldığı için cevap yazılamaz.");
		waitForText("empty", "Henüz yorum yok");
	}

	@Test
	@DisplayName("Yirmiden çok yorumun devamı sayfanın sonuna inince gelir")
	void loadsMoreReviews() {
		Review oldest = testBusinesses.addReview(pitch, 5);
		for (int count = 1; count <= 20; count++) {
			testBusinesses.addReview(pitch, 4);
		}
		openReviews();
		find("list");
		assertThat(driver.findElements(By.cssSelector("[data-testid='review-" + oldest.getId() + "']"))).isEmpty();

		driver.executeScript("window.scrollTo(0, document.body.scrollHeight)");

		find("review-" + oldest.getId());
	}

	@Test
	@DisplayName("Yayında olmayan sahanın yorumlarını oyuncu göremez, sahibi görür (FR-15)")
	void hidesReviewsOfUnpublishedPitch() {
		Pitch unpublished = testBusinesses.addPitch(business, "B Sahası");
		Review review = testBusinesses.addReview(unpublished, 5);

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + unpublished.getId() + "/reviews");
		waitForText("pitch-hidden", "Saha şu an yayında değil");

		loginAs(business.getOwner());
		open("/pitches/" + unpublished.getId() + "/reviews");
		waitForText("review-" + review.getId(), "Zemin çok iyi.");
	}

	private void openReviews() {
		open("/pitches/" + pitch.getId() + "/reviews");
	}

	private void assertNoReplyButton(Review review) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='write-reply-" + review.getId() + "']"))).isEmpty();
	}

}
