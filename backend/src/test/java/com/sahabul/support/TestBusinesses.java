package com.sahabul.support;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.Payment;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PitchWorkingHour;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.SlotClosure;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.PaymentStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import com.sahabul.repository.PaymentRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.PitchWorkingHourRepository;
import com.sahabul.repository.ReviewReplyRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.SlotClosureRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

/** Testlere işletme, çalışanı, sahası, sahanın rezervasyonlarını ve yorumlarını hazırlar. */
@TestComponent
@RequiredArgsConstructor
public class TestBusinesses {

	private static final Instant FIRST_REVIEWED_MATCH = Instant.parse("2026-01-01T00:00:00Z");

	private final TestUsers testUsers;

	private final DistrictRepository districtRepository;

	private final BusinessRepository businessRepository;

	private final InvitationRepository invitationRepository;

	private final InvitationRecipientRepository invitationRecipientRepository;

	private final EmployeeRepository employeeRepository;

	private final PitchRepository pitchRepository;

	private final PitchWorkingHourRepository pitchWorkingHourRepository;

	private final BookingRepository bookingRepository;

	private final PaymentRepository paymentRepository;

	private final SlotClosureRepository slotClosureRepository;

	private final ReviewRepository reviewRepository;

	private final ReviewReplyRepository reviewReplyRepository;

	// İşletme ve çalışan

	/** Yeni bir sahip ve onun onaylı işletmesi kaydedilir. */
	public Business create() {
		return create(BusinessStatus.APPROVED);
	}

	/** Yeni bir sahip ve onun, başvurusu verilen durumdaki işletmesi kaydedilir. */
	public Business create(BusinessStatus status) {
		User owner = testUsers.create(UserRole.OWNER);

		Business business = new Business();
		business.setOwner(owner);
		business.setDistrict(districtRepository.findAll().getFirst());
		business.setName("Örnek Halı Saha");
		business.setPhone("+902160000000");
		business.setAddress("Örnek Mah. 1. Sok. No: 1");
		// Sahibin kimliği, her işletmenin farklı vergi numarası olmasını sağlar
		business.setTaxNumber("1000" + owner.getId());
		business.setStatus(status);
		business.setSubmittedAt(Instant.now());
		if (status != BusinessStatus.PENDING) {
			business.setDecidedAt(Instant.now());
		}
		if (status == BusinessStatus.REJECTED) {
			business.setRejectionReason("Açık adres eksik.");
		}
		return businessRepository.save(business);
	}

	/** Yeni bir kullanıcı, daveti kabul etmiş çalışan olarak kaydedilir. */
	public User hire(Business business) {
		User user = testUsers.create(UserRole.EMPLOYEE);
		hire(business, user);
		return user;
	}

	/** Verilen kullanıcı, daveti kabul etmiş çalışan olarak kaydedilir. */
	public Employee hire(Business business, User user) {
		Invitation invitation = new Invitation();
		invitation.setBusiness(business);
		invitation.setWantedCount(1);
		invitation.setExpiresAt(Instant.now());
		invitationRepository.save(invitation);

		InvitationRecipient recipient = new InvitationRecipient();
		recipient.setInvitation(invitation);
		recipient.setFullName(user.getFullName());
		recipient.setEmail(user.getEmail());
		recipient.setCodeHash("x");
		recipient.setAcceptedAt(Instant.now());
		invitationRecipientRepository.save(recipient);

		Employee employee = new Employee();
		employee.setBusiness(business);
		employee.setUser(user);
		employee.setInvitationRecipient(recipient);
		return employeeRepository.save(employee);
	}

	// Saha

	/** Yayında olmayan, fiyatı ve çalışma saati girilmemiş bir saha kaydedilir. */
	public Pitch addPitch(Business business) {
		return addPitch(business, "A Sahası");
	}

	public Pitch addPitch(Business business, String name) {
		return pitchRepository.save(newPitch(business, name));
	}

	/** Yayında olan, fiyatları ve çalışma saatleri tamam bir saha kaydedilir. */
	public Pitch addPublishedPitch(Business business) {
		return addPublishedPitch(business, "A Sahası");
	}

	public Pitch addPublishedPitch(Business business, String name) {
		Pitch pitch = newPitch(business, name);
		pitch.setWeekdayDayPrice(new BigDecimal("900"));
		pitch.setWeekdayEveningPrice(new BigDecimal("1500"));
		pitch.setWeekendDayPrice(new BigDecimal("1200"));
		pitch.setWeekendEveningPrice(new BigDecimal("1800"));
		pitch.setEveningStartHour(18);
		pitch.setPublished(true);
		pitchRepository.save(pitch);
		addHours(pitch);
		return pitch;
	}

	/** Sahayı haftanın her günü 10:00-00:00 açar. */
	public void addHours(Pitch pitch) {
		for (int day = 1; day <= 7; day++) {
			PitchWorkingHour hours = new PitchWorkingHour();
			hours.setPitch(pitch);
			hours.setDayOfWeek(day);
			hours.setOpenHour(10);
			hours.setCloseHour(0);
			hours.setValidFrom(LocalDate.of(2026, 1, 1));
			pitchWorkingHourRepository.save(hours);
		}
	}

	private Pitch newPitch(Business business, String name) {
		Pitch pitch = new Pitch();
		pitch.setBusiness(business);
		pitch.setName(name);
		pitch.setCovered(true);
		pitch.setPlayersPerSide(7);
		return pitch;
	}

	/** Sahanın saatini sahip kapatır; startsAt tam saat olmalıdır. */
	public SlotClosure addClosure(Pitch pitch, Instant startsAt) {
		User owner = pitch.getBusiness().getOwner();

		SlotClosure closure = new SlotClosure();
		closure.setPitch(pitch);
		closure.setStartsAt(startsAt);
		closure.setClosedByUser(owner);
		closure.setClosedByName(owner.getFullName());
		return slotClosureRepository.save(closure);
	}

	// Rezervasyon: startsAt tam saat olmalıdır

	/** Yeni bir oyuncunun kesinleşmiş rezervasyonu kaydedilir. */
	public Booking addBooking(Pitch pitch, Instant startsAt) {
		return bookingRepository.save(newAppBooking(pitch, BookingStatus.CONFIRMED, startsAt, startsAt));
	}

	/** Yeni bir oyuncunun, ödemesi alınmış rezervasyonu kaydedilir; iptal edilince ücreti iade edilebilir. */
	public Booking addPaidBooking(Pitch pitch, Instant startsAt) {
		Booking booking = addBooking(pitch, startsAt);

		Payment payment = new Payment();
		payment.setBooking(booking);
		payment.setRequestId(UUID.randomUUID());
		payment.setAmount(booking.getPrice());
		payment.setStatus(PaymentStatus.SUCCEEDED);
		paymentRepository.save(payment);
		return booking;
	}

	/** Yeni bir oyuncunun, ödemesi beklenen saati kaydedilir. */
	public Booking addHold(Pitch pitch, Instant startsAt, Instant holdExpiresAt) {
		return bookingRepository.save(newAppBooking(pitch, BookingStatus.HELD, startsAt, holdExpiresAt));
	}

	/** Sahibin, telefonla arayan "Örnek Müşteri" için girdiği rezervasyon kaydedilir. */
	public Booking addPhoneBooking(Pitch pitch, Instant startsAt) {
		User owner = pitch.getBusiness().getOwner();

		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setSource(BookingSource.PHONE);
		booking.setStatus(BookingStatus.CONFIRMED);
		booking.setStartsAt(startsAt);
		booking.setPrice(new BigDecimal("1500"));
		booking.setCustomerName("Örnek Müşteri");
		booking.setCustomerPhone("+905000000000");
		booking.setCreatedByUser(owner);
		booking.setCreatedByName(owner.getFullName());
		return bookingRepository.save(booking);
	}

	// Yorum

	/** Yeni bir oyuncunun geçmiş bir rezervasyonu ve ona yazdığı yorum kaydedilir. */
	public Review addReview(Pitch pitch, int rating) {
		Review review = new Review();
		// Her yorum başka bir saatin rezervasyonuna yazılır
		Instant startsAt = FIRST_REVIEWED_MATCH.plus(Duration.ofHours(reviewRepository.count()));
		review.setBooking(addBooking(pitch, startsAt));
		review.setRating(rating);
		review.setComment("Zemin çok iyi.");
		return reviewRepository.save(review);
	}

	/** İşletmenin sahibi yazarsa cevap işletme adınadır. */
	public ReviewReply addReply(Review review, User author, String text) {
		ReviewReply reply = new ReviewReply();
		reply.setReview(review);
		reply.setAuthor(author);
		reply.setBusinessReply(author.getRole() == UserRole.OWNER);
		reply.setText(text);
		return reviewReplyRepository.save(reply);
	}

	private Booking newAppBooking(Pitch pitch, BookingStatus status, Instant startsAt, Instant holdExpiresAt) {
		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setPlayer(testUsers.create(UserRole.PLAYER));
		booking.setSource(BookingSource.APP);
		booking.setStatus(status);
		booking.setStartsAt(startsAt);
		booking.setPrice(new BigDecimal("1500"));
		booking.setHoldExpiresAt(holdExpiresAt);
		return booking;
	}

}
