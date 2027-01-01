package com.sahabul.e2e.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 11 ve 12: oyuncunun oynadığı maçı değerlendirmesi. */
class BookingReviewPageTest extends BrowserTestBase {

	private final LocalDate today = LocalDate.now(TurkeyTime.ZONE);

	@Autowired
	private ReviewRepository reviewRepository;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	@Test
	@DisplayName("Oyuncu oynadığı maça puan ve yorum verir; yorum saha sayfasında görünür (FR-45, FR-46)")
	void reviewsPlayedMatch() {
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(today.minusDays(2), 20));
		loginAs(booking.getPlayer());
		open("/bookings");
		click("tab-past");
		waitForText("booking-" + booking.getId(), "Değerlendir");
		click("booking-" + booking.getId());

		click("review");
		click("field-rating-4");
		type("field-comment", "Soyunma odası küçük.");
		click("submit");

		waitForText("booking-detail", "Değerlendirmen");
		waitForText("booking-detail", "Soyunma odası küçük.");
		waitUntilGone("review");
		// Listedeki kartta "Değerlendir" yerine verilen puan görünür
		assertThat(find("booking-" + booking.getId()).getText()).doesNotContain("Değerlendir");
		find("booking-" + booking.getId()).findElement(By.cssSelector("[aria-label='5 üzerinden 4 yıldız']"));

		open("/pitches/" + pitch.getId());
		waitForText("rating-summary", "4,0");
		Review review = reviewRepository.findAll().getFirst();
		waitForText("review-" + review.getId(), "Soyunma odası küçük.");
	}

	@Test
	@DisplayName("Puan veya yorum eksikse değerlendirme gönderilmez, yalnız eksik olanın hatası yazılır (FR-45)")
	void requiresRatingAndComment() {
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(today.minusDays(2), 20));
		loginAs(booking.getPlayer());
		open("/bookings/" + booking.getId());
		click("review");

		click("submit");
		waitForText("error-rating", "Puan seç.");
		waitForText("error-comment", "Yorumunu yaz.");

		click("field-rating-5");
		click("submit");
		waitForText("error-comment", "Yorumunu yaz.");
		waitUntilGone("error-rating");
		assertThat(reviewRepository.count()).isZero();
	}

	@Test
	@DisplayName("Oynanmamış maç değerlendirilemez (FR-45)")
	void hidesReviewBeforeMatch() {
		Booking booking = testBusinesses.addPaidBooking(pitch, TurkeyTime.at(today.plusDays(2), 20));
		loginAs(booking.getPlayer());

		open("/bookings/" + booking.getId());

		waitForText("status", "Kesinleşti");
		assertNotOnPage("review");
	}

	@Test
	@DisplayName("Yorumu kaldırılan oyuncu ne yorumunu görür ne yeniden değerlendirir (FR-63)")
	void hidesRemovedReview() {
		Review review = testBusinesses.addReview(pitch, 1);
		review.setRemovedAt(Instant.now());
		reviewRepository.save(review);
		loginAs(review.getBooking().getPlayer());

		open("/bookings/" + review.getBooking().getId());

		waitForText("status", "Oynandı");
		assertNotOnPage("review");
		assertNotOnPage("review-" + review.getId());
	}

	private void assertNotOnPage(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
