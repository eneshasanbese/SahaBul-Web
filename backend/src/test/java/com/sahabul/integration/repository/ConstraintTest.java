package com.sahabul.integration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.District;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Payment;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PitchPhoto;
import com.sahabul.entity.PitchWorkingHour;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.ComplaintResult;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PaymentStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * Yanlış kaydı veritabanının reddettiğini sınar.
 * Kaydın doğru nedenle reddedildiği, hatadaki kısıt adından anlaşılır.
 * {@code @Transactional}, her testin eklediği kayıtları test bitince geri alır.
 */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ConstraintTest {

	/** Kayıtların zorunlu tarih alanlarına yazılan sıradan bir an; testlerin sonucunu etkilemez. */
	private static final Instant NOW = Instant.parse("2027-01-05T09:00:00Z");

	/** Sondaki Z, UTC demektir; Türkiye 3 saat ileridedir. Bu saat Türkiye'de 21.00'dir. */
	private static final Instant SLOT = Instant.parse("2027-01-10T18:00:00Z");

	/** Türkiye saatiyle 22.00. */
	private static final Instant NEXT_SLOT = Instant.parse("2027-01-10T19:00:00Z");

	@Autowired
	private EntityManager entityManager;

	private User player;

	private User owner;

	private District district;

	private Pitch pitch;

	/** Her testten önce veritabanına bir oyuncu, bir işletme sahibi, onun işletmesi ve sahası kaydedilir. */
	@BeforeEach
	void saveCommonRecords() {
		player = newUser(UserRole.PLAYER, "oyuncu@example.com", "+905000000001");
		save(player);

		owner = newUser(UserRole.OWNER, "sahip@example.com", "+905000000002");
		save(owner);

		district = entityManager
				.createQuery("select d from District d where d.name = 'Kadıköy'", District.class)
				.getSingleResult();

		Business business = newBusiness(owner, "1111111111");
		save(business);

		pitch = new Pitch();
		pitch.setBusiness(business);
		pitch.setName("Saha 1");
		pitch.setPlayersPerSide(7);
		save(pitch);
	}

	// Hesap

	@Test
	@DisplayName("Doğrulanmış iki hesap aynı telefonu kullanamaz (FR-01)")
	void rejectsSamePhoneOnTwoVerifiedAccounts() {
		User secondPlayer = newUser(UserRole.PLAYER, "ikinci@example.com", player.getPhone());

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(secondPlayer));

		assertThat(error.getConstraintName()).isEqualTo("uk_users_phone");
	}

	@Test
	@DisplayName("Doğrulanmamış hesap, başkasının telefonuyla kaydedilebilir")
	void acceptsUsedPhoneOnUnverifiedAccount() {
		User secondPlayer = newUser(UserRole.PLAYER, "ikinci@example.com", player.getPhone());
		secondPlayer.setStatus(UserStatus.UNVERIFIED);

		// Kayıt reddedilirse save hata fırlatır ve test burada başarısız olur
		save(secondPlayer);

		// Kaydın numarasını (id) veritabanı verir
		assertThat(secondPlayer.getId()).isNotNull();
	}

	@Test
	@DisplayName("Oyuncu telefonsuz kaydedilemez")
	void rejectsPlayerWithoutPhone() {
		User playerWithoutPhone = newUser(UserRole.PLAYER, "ikinci@example.com", null);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(playerWithoutPhone));

		assertThat(error.getConstraintName()).isEqualTo("ck_users_phone");
	}

	@Test
	@DisplayName("Yönetici telefonla kaydedilemez")
	void rejectsAdminWithPhone() {
		User adminWithPhone = newUser(UserRole.ADMIN, "yonetici@example.com", "+905009999999");

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(adminWithPhone));

		assertThat(error.getConstraintName()).isEqualTo("ck_users_phone");
	}

	@Test
	@DisplayName("Doğrulama kodunda bekleyen bilgilerden yalnız telefon dolu olamaz")
	void rejectsCodeWithOnlyPendingPhone() {
		// Bekleyen ad, telefon, parola ve rolün ya dördü de dolu ya dördü de boş olmalıdır
		VerificationCode code = new VerificationCode();
		code.setUser(player);
		code.setPurpose(CodePurpose.EMAIL_VERIFICATION);
		code.setCodeHash("x");
		code.setExpiresAt(NOW);
		code.setPendingPhone("+905009999999");

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(code));

		assertThat(error.getConstraintName()).isEqualTo("ck_verification_codes_pending");
	}

	// İşletme: bir sahibin tek işletmesi olabildiği için bu testler yeni bir sahip kaydeder

	@Test
	@DisplayName("Vergi numarası harf içeremez (FR-11)")
	void rejectsTaxNumberWithLetters() {
		User newOwner = newUser(UserRole.OWNER, "yeni.sahip@example.com", "+905000000003");
		save(newOwner);
		Business business = newBusiness(newOwner, "12345A7890");

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(business));

		assertThat(error.getConstraintName()).isEqualTo("ck_businesses_tax_number");
	}

	@Test
	@DisplayName("Başvuru gerekçe yazılmadan reddedilemez (FR-12)")
	void rejectsRejectedApplicationWithoutReason() {
		// Gerekçe (rejectionReason) boş bırakılır
		User newOwner = newUser(UserRole.OWNER, "yeni.sahip@example.com", "+905000000003");
		save(newOwner);
		Business business = newBusiness(newOwner, "2222222222");
		business.setStatus(BusinessStatus.REJECTED);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(business));

		assertThat(error.getConstraintName()).isEqualTo("ck_businesses_rejection_reason");
	}

	@Test
	@DisplayName("Karar bekleyen başvurunun karar tarihi olamaz (FR-12)")
	void rejectsPendingApplicationWithDecisionDate() {
		User newOwner = newUser(UserRole.OWNER, "yeni.sahip@example.com", "+905000000003");
		save(newOwner);
		Business business = newBusiness(newOwner, "2222222222");
		business.setStatus(BusinessStatus.PENDING);
		business.setDecidedAt(NOW);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(business));

		assertThat(error.getConstraintName()).isEqualTo("ck_businesses_decided_at");
	}

	// Saha

	@Test
	@DisplayName("Sahaya altıncı fotoğraf eklenemez (FR-15)")
	void rejectsSixthPhoto() {
		// Bir sahanın en çok 5 fotoğrafı olur, sıra numarası 1 ile 5 arasındadır
		PitchPhoto photo = new PitchPhoto();
		photo.setPitch(pitch);
		photo.setSortOrder(6);
		photo.setImage(new byte[] {1});
		photo.setThumbnail(new byte[] {1});

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(photo));

		assertThat(error.getConstraintName()).isEqualTo("ck_pitch_photos_sort_order");
	}

	@Test
	@DisplayName("Açılış saati olan günün kapanış saati boş olamaz (FR-16)")
	void rejectsOpeningHourWithoutClosingHour() {
		// Kapanış saati (closeHour) boş bırakılır
		PitchWorkingHour workingHour = new PitchWorkingHour();
		workingHour.setPitch(pitch);
		workingHour.setDayOfWeek(1);
		workingHour.setOpenHour(10);
		workingHour.setValidFrom(LocalDate.of(2027, 1, 1));

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(workingHour));

		assertThat(error.getConstraintName()).isEqualTo("ck_pitch_working_hours_hours");
	}

	// Rezervasyon

	@Test
	@DisplayName("Aynı sahanın aynı saatine ikinci etkin rezervasyon yapılamaz (FR-27)")
	void rejectsSecondActiveBookingInSameSlot() {
		Booking firstBooking = newAppBooking(SLOT);
		save(firstBooking);
		Booking secondBooking = newPhoneBooking(SLOT);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(secondBooking));

		assertThat(error.getConstraintName()).isEqualTo("uk_bookings_pitch_id_starts_at");
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyonun saatine yeni rezervasyon yapılabilir")
	void acceptsNewBookingInCancelledSlot() {
		Booking cancelledBooking = newAppBooking(SLOT);
		cancel(cancelledBooking, owner, "Saha bakımda");
		save(cancelledBooking);
		Booking newBooking = newAppBooking(SLOT);

		// Kayıt reddedilirse save hata fırlatır ve test burada başarısız olur
		save(newBooking);

		// Kaydın numarasını (id) veritabanı verir
		assertThat(newBooking.getId()).isNotNull();
	}

	@Test
	@DisplayName("Oyuncu aynı anda iki saati ödeme için ayıramaz (FR-28)")
	void rejectsSecondHeldSlotOfSamePlayer() {
		// HELD, saatin ödeme bitene kadar oyuncuya ayrıldığını gösterir
		Booking firstBooking = newAppBooking(SLOT);
		firstBooking.setStatus(BookingStatus.HELD);
		save(firstBooking);
		Booking secondBooking = newAppBooking(NEXT_SLOT);
		secondBooking.setStatus(BookingStatus.HELD);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(secondBooking));

		assertThat(error.getConstraintName()).isEqualTo("uk_bookings_player_id");
	}

	@Test
	@DisplayName("Rezervasyon buçuklu saatte başlayamaz")
	void rejectsBookingAtHalfHour() {
		// 17.30 UTC, Türkiye saatiyle 20.30'dur
		Instant halfPastEight = Instant.parse("2027-01-10T17:30:00Z");
		Booking booking = newAppBooking(halfPastEight);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_starts_at");
	}

	@Test
	@DisplayName("Uygulamadan yapılan rezervasyon oyuncusuz olamaz")
	void rejectsAppBookingWithoutPlayer() {
		Booking booking = newAppBooking(SLOT);
		booking.setPlayer(null);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_app");
	}

	@Test
	@DisplayName("Telefon rezervasyonu müşteri adı olmadan kaydedilemez (FR-30)")
	void rejectsPhoneBookingWithoutCustomerName() {
		Booking booking = newPhoneBooking(SLOT);
		booking.setCustomerName(null);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_phone");
	}

	@Test
	@DisplayName("Uygulamadan yapılan rezervasyona müşteri adı yazılamaz (FR-30)")
	void rejectsAppBookingWithCustomerName() {
		Booking booking = newAppBooking(SLOT);
		booking.setCustomerName("Örnek Müşteri");

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_phone");
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyonda iptal bilgileri boş olamaz")
	void rejectsCancelledBookingWithoutCancelInfo() {
		// Kimin, ne zaman iptal ettiği yazılmaz
		Booking booking = newAppBooking(SLOT);
		booking.setStatus(BookingStatus.CANCELLED);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_cancelled");
	}

	@Test
	@DisplayName("İşletme sahibi gerekçe yazmadan iptal edemez (FR-42)")
	void rejectsOwnerCancelWithoutReason() {
		Booking booking = newAppBooking(SLOT);
		cancel(booking, owner, null);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(booking));

		assertThat(error.getConstraintName()).isEqualTo("ck_bookings_cancel_reason");
	}

	@Test
	@DisplayName("Oyuncu gerekçe yazmadan iptal edebilir")
	void acceptsPlayerCancelWithoutReason() {
		Booking booking = newAppBooking(SLOT);
		cancel(booking, player, null);

		// Kayıt reddedilirse save hata fırlatır ve test burada başarısız olur
		save(booking);

		// Kaydın numarasını (id) veritabanı verir
		assertThat(booking.getId()).isNotNull();
	}

	// Ödeme

	@Test
	@DisplayName("Reddedilen ödemenin nedeni boş olamaz (FR-37)")
	void rejectsDeclinedPaymentWithoutReason() {
		// Ret nedeni (declineReason) boş bırakılır
		Booking booking = newAppBooking(SLOT);
		save(booking);
		Payment payment = newPayment(booking, PaymentStatus.DECLINED);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(payment));

		assertThat(error.getConstraintName()).isEqualTo("ck_payments_declined");
	}

	@Test
	@DisplayName("Bir rezervasyon iki kez başarıyla ödenemez (FR-35)")
	void rejectsSecondSuccessfulPayment() {
		Booking booking = newAppBooking(SLOT);
		save(booking);
		Payment firstPayment = newPayment(booking, PaymentStatus.SUCCEEDED);
		save(firstPayment);
		Payment secondPayment = newPayment(booking, PaymentStatus.SUCCEEDED);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(secondPayment));

		assertThat(error.getConstraintName()).isEqualTo("uk_payments_booking_id");
	}

	// Oyuncu ilanı

	@Test
	@DisplayName("Bir rezervasyon için ikinci açık ilan verilemez")
	void rejectsSecondOpenAdForBooking() {
		Booking booking = newAppBooking(SLOT);
		save(booking);
		PlayerAd firstAd = newAd(booking);
		save(firstAd);
		PlayerAd secondAd = newAd(booking);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(secondAd));

		assertThat(error.getConstraintName()).isEqualTo("uk_player_ads_booking_id");
	}

	@Test
	@DisplayName("İlanı kapanmış rezervasyon için yeni ilan verilebilir")
	void acceptsNewAdAfterClosedAd() {
		Booking booking = newAppBooking(SLOT);
		save(booking);
		PlayerAd closedAd = newAd(booking);
		closedAd.setStatus(AdStatus.CLOSED);
		closedAd.setCloseReason(AdCloseReason.OWNER);
		save(closedAd);
		PlayerAd openAd = newAd(booking);

		// Kayıt reddedilirse save hata fırlatır ve test burada başarısız olur
		save(openAd);

		// Kaydın numarasını (id) veritabanı verir
		assertThat(openAd.getId()).isNotNull();
	}

	@Test
	@DisplayName("İlanda kişi başı ücret eksi olamaz (FR-49)")
	void rejectsNegativeFee() {
		// 0 TL geçerlidir; -0,01 kabul edilmeyen en yakın tutardır
		Booking booking = newAppBooking(SLOT);
		save(booking);
		PlayerAd ad = newAd(booking);
		save(ad);
		AdPosition position = newPosition(ad);
		position.setFeePerPerson(new BigDecimal("-0.01"));

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(position));

		assertThat(error.getConstraintName()).isEqualTo("ck_ad_positions_fee_per_person");
	}

	@Test
	@DisplayName("Katılma isteği başka bir ilanın oyuncu satırına yapılamaz")
	void rejectsJoinRequestToPositionOfAnotherAd() {
		// İki ayrı rezervasyonun iki ayrı ilanı vardır, oyuncu satırı ikinci ilanındır
		Booking firstBooking = newAppBooking(SLOT);
		save(firstBooking);
		PlayerAd firstAd = newAd(firstBooking);
		save(firstAd);

		Booking secondBooking = newAppBooking(NEXT_SLOT);
		save(secondBooking);
		PlayerAd secondAd = newAd(secondBooking);
		save(secondAd);
		AdPosition positionOfSecondAd = newPosition(secondAd);
		save(positionOfSecondAd);

		User applicant = newUser(UserRole.PLAYER, "istekli@example.com", "+905000000003");
		save(applicant);
		JoinRequest request = newJoinRequest(firstAd, positionOfSecondAd, applicant);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(request));

		assertThat(error.getConstraintName()).isEqualTo("fk_join_requests_ad_position_id_ad_id");
	}

	@Test
	@DisplayName("Oyuncu aynı ilana ikinci kez katılma isteği gönderemez (FR-51)")
	void rejectsSecondJoinRequestOfSamePlayer() {
		// İlanda iki oyuncu satırı vardır; oyuncu ikisine de istek gönderir
		Booking booking = newAppBooking(SLOT);
		save(booking);
		PlayerAd ad = newAd(booking);
		save(ad);
		AdPosition firstPosition = newPosition(ad);
		save(firstPosition);
		AdPosition secondPosition = newPosition(ad);
		save(secondPosition);

		User applicant = newUser(UserRole.PLAYER, "istekli@example.com", "+905000000003");
		save(applicant);
		JoinRequest firstRequest = newJoinRequest(ad, firstPosition, applicant);
		save(firstRequest);
		JoinRequest secondRequest = newJoinRequest(ad, secondPosition, applicant);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class,
				() -> save(secondRequest));

		assertThat(error.getConstraintName()).isEqualTo("uk_join_requests_ad_id_player_id");
	}

	// Şikâyet

	@Test
	@DisplayName("Şikâyetin hedefi boş olamaz (FR-62)")
	void rejectsComplaintWithoutTarget() {
		// Şikâyet bir yoruma, cevaba veya ilana yapılır; burada üçü de boştur
		Complaint complaint = new Complaint();
		complaint.setReporter(player);
		complaint.setReporterName("Örnek Kişi");
		complaint.setReason(ComplaintReason.SPAM);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(complaint));

		assertThat(error.getConstraintName()).isEqualTo("ck_complaints_target");
	}

	@Test
	@DisplayName("Sonuçlanan şikâyetin sonuç tarihi boş olamaz (FR-63)")
	void rejectsComplaintResultWithoutDate() {
		// Sonuç tarihi (resolvedAt) boş bırakılır
		Booking booking = newAppBooking(SLOT);
		save(booking);
		PlayerAd ad = newAd(booking);
		save(ad);
		Complaint complaint = new Complaint();
		complaint.setReporter(player);
		complaint.setReporterName("Örnek Kişi");
		complaint.setReason(ComplaintReason.SPAM);
		complaint.setAd(ad);
		complaint.setResult(ComplaintResult.REJECTED);

		ConstraintViolationException error = assertThrows(ConstraintViolationException.class, () -> save(complaint));

		assertThat(error.getConstraintName()).isEqualTo("ck_complaints_resolved");
	}

	// Yardımcılar: "new" ile başlayanlar geçerli bir kayıt hazırlar ama kaydetmez

	/** Kaydı veritabanına yazar. flush, yazmayı ertelemez; kısıt hatası bu satırda ortaya çıkar. */
	private void save(Object record) {
		entityManager.persist(record);
		entityManager.flush();
	}

	private User newUser(UserRole role, String email, String phone) {
		User user = new User();
		user.setFullName("Örnek Kişi");
		user.setEmail(email);
		user.setPhone(phone);
		user.setPasswordHash("x");
		user.setRole(role);
		user.setStatus(UserStatus.ACTIVE);
		return user;
	}

	private Business newBusiness(User businessOwner, String taxNumber) {
		Business business = new Business();
		business.setOwner(businessOwner);
		business.setDistrict(district);
		business.setName("Örnek Halı Saha");
		business.setPhone("+902120000000");
		business.setAddress("Örnek Cadde 1");
		business.setTaxNumber(taxNumber);
		business.setStatus(BusinessStatus.APPROVED);
		business.setSubmittedAt(NOW);
		business.setDecidedAt(NOW);
		return business;
	}

	/** Oyuncunun uygulamadan yaptığı rezervasyon. */
	private Booking newAppBooking(Instant startsAt) {
		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setSource(BookingSource.APP);
		booking.setStatus(BookingStatus.CONFIRMED);
		booking.setStartsAt(startsAt);
		booking.setPrice(new BigDecimal("900.00"));
		booking.setPlayer(player);
		booking.setHoldExpiresAt(NOW);
		return booking;
	}

	/** Müşterinin telefonla yaptırdığı, işletme sahibinin girdiği rezervasyon. */
	private Booking newPhoneBooking(Instant startsAt) {
		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setSource(BookingSource.PHONE);
		booking.setStatus(BookingStatus.CONFIRMED);
		booking.setStartsAt(startsAt);
		booking.setPrice(new BigDecimal("900.00"));
		booking.setCustomerName("Örnek Müşteri");
		booking.setCustomerPhone("+905008888888");
		booking.setCreatedByUser(owner);
		booking.setCreatedByName("Örnek Kişi");
		return booking;
	}

	/** Rezervasyonu iptal edilmiş duruma getirir. */
	private void cancel(Booking booking, User cancelledBy, String reason) {
		booking.setStatus(BookingStatus.CANCELLED);
		booking.setCancelledAt(NOW);
		booking.setCancelledByUser(cancelledBy);
		booking.setCancelledByName(cancelledBy.getFullName());
		booking.setCancelledByRole(cancelledBy.getRole());
		booking.setCancelReason(reason);
	}

	private Payment newPayment(Booking booking, PaymentStatus status) {
		Payment payment = new Payment();
		payment.setBooking(booking);
		payment.setRequestId(UUID.randomUUID());
		payment.setAmount(booking.getPrice());
		payment.setStatus(status);
		return payment;
	}

	private PlayerAd newAd(Booking booking) {
		PlayerAd ad = new PlayerAd();
		ad.setBooking(booking);
		ad.setStatus(AdStatus.OPEN);
		return ad;
	}

	/** İlanda aranan oyuncu satırı: kaç kişi, hangi mevki, hangi seviye. */
	private AdPosition newPosition(PlayerAd ad) {
		AdPosition position = new AdPosition();
		position.setAd(ad);
		position.setNeededCount(1);
		position.setPosition(PlayerPosition.ANY);
		position.setLevel(PlayerLevel.INTERMEDIATE);
		position.setFeePerPerson(BigDecimal.ZERO);
		return position;
	}

	private JoinRequest newJoinRequest(PlayerAd ad, AdPosition position, User applicant) {
		JoinRequest request = new JoinRequest();
		request.setAd(ad);
		request.setAdPosition(position);
		request.setPlayer(applicant);
		request.setStatus(JoinRequestStatus.PENDING);
		request.setStatusChangedAt(NOW);
		return request;
	}

}
