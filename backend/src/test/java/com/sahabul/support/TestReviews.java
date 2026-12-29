package com.sahabul.support;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.ReviewRepository;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

/** Testlere, yorum yapılmış bir maç hazırlar. */
@TestComponent
@RequiredArgsConstructor
public class TestReviews {

	private final TestUsers testUsers;

	private final DistrictRepository districtRepository;

	private final BusinessRepository businessRepository;

	private final PitchRepository pitchRepository;

	private final BookingRepository bookingRepository;

	private final ReviewRepository reviewRepository;

	/** Yeni bir sahip, onun işletmesi, sahası, oyuncunun oradaki maçı ve maçın yorumu kaydedilir. */
	public Review create(User player) {
		Business business = new Business();
		business.setOwner(testUsers.create(UserRole.OWNER));
		business.setDistrict(districtRepository.findAll().getFirst());
		business.setName("Örnek Halı Saha");
		business.setPhone("+902160000000");
		business.setAddress("Örnek Mahallesi 1");
		business.setTaxNumber("1234567890");
		business.setStatus(BusinessStatus.APPROVED);
		business.setSubmittedAt(Instant.now());
		business.setDecidedAt(Instant.now());
		businessRepository.save(business);

		Pitch pitch = new Pitch();
		pitch.setBusiness(business);
		pitch.setName("A Sahası");
		pitch.setPlayersPerSide(7);
		pitchRepository.save(pitch);

		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setPlayer(player);
		booking.setSource(BookingSource.APP);
		booking.setStatus(BookingStatus.CONFIRMED);
		booking.setStartsAt(Instant.parse("2026-12-26T18:00:00Z"));
		booking.setPrice(new BigDecimal("1500"));
		booking.setHoldExpiresAt(Instant.parse("2026-12-20T18:05:00Z"));
		bookingRepository.save(booking);

		Review review = new Review();
		review.setBooking(booking);
		review.setRating(5);
		review.setComment("Zemin çok iyi.");
		return reviewRepository.save(review);
	}

}
