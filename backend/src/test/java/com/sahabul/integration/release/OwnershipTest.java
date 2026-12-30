package com.sahabul.integration.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.sahabul.auth.AccessRule;
import com.sahabul.auth.AccessRules;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestPhotos;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/** Rolü uygun ama kaydın sahibi olmayan kişilerin istekleri. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class OwnershipTest {

	/** Kimliği yazılan kayıt kişiye bağlı değildir: her oyuncu her ilanı görür, her sahayı favorisine ekler. */
	private static final Set<String> NOT_OWNED = Set.of("GET /api/ads/{id}", "PUT /api/favorites/{pitchId}",
			"DELETE /api/favorites/{pitchId}");

	/** Denenen istek. Kimlikler, adresteki süslü parantezlerin yerine sırayla yazılır. */
	private record Attempt(User user, int status, String address, String body, Object... ids) {
	}

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private TestAds testAds;

	@Autowired
	private JdbcTemplate jdbc;

	private LocalDate monday;

	// A işletmesi ve kayıtları

	private User ownerA;

	private User employeeA;

	private Pitch pitch;

	private Long photoId;

	private Long closureId;

	private Long recipientId;

	private Long employeeRecordId;

	// Oyuncuların kayıtları

	/** Yarının kesinleşmiş rezervasyonu; ödemesi ve ilanı vardır. */
	private Booking booking;

	private UUID paymentRequestId;

	private Booking hold;

	/** Dün oynanmış, yorum yazılmamış maç. */
	private Booking playedBooking;

	private Review review;

	private ReviewReply playerReply;

	private ReviewReply businessReply;

	private PlayerAd ad;

	private AdPosition adPosition;

	private JoinRequest pendingRequest;

	private JoinRequest acceptedRequest;

	private Long notificationId;

	// İsteği atan yabancılar

	private User ownerB;

	private User employeeB;

	private User otherPlayer;

	/** Pazartesi 12:00'de bütün kayıtlar hazırdır; her istek, sahibinden gelse geçerli olurdu. */
	@BeforeEach
	void saveRecords() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12));
		LocalDate sunday = monday.minusDays(1);
		LocalDate tuesday = monday.plusDays(1);

		Business businessA = testBusinesses.create();
		ownerA = businessA.getOwner();
		employeeA = testUsers.create(UserRole.EMPLOYEE);
		employeeRecordId = testBusinesses.hire(businessA, employeeA).getId();
		recipientId = testInvitations.invite(businessA, "davetli@example.com", "012345").getId();
		pitch = testBusinesses.addPublishedPitch(businessA);
		photoId = jdbc.queryForObject("""
				INSERT INTO pitch_photos (pitch_id, image, thumbnail, sort_order) VALUES (?, 'x', 'x', 1)
				RETURNING id""", Long.class, pitch.getId());
		closureId = testBusinesses.addClosure(pitch, TurkeyTime.at(tuesday, 15)).getId();

		booking = testBusinesses.addBooking(pitch, TurkeyTime.at(tuesday, 20));
		paymentRequestId = UUID.randomUUID();
		jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) VALUES (?, ?, 1500, 'SUCCEEDED')",
				booking.getId(), paymentRequestId);
		hold = testBusinesses.addHold(pitch, TurkeyTime.at(tuesday, 21), clock.instant().plusSeconds(300));
		playedBooking = testBusinesses.addBooking(pitch, TurkeyTime.at(sunday, 21));
		review = testBusinesses.addReview(pitch, 5);
		playerReply = testBusinesses.addReply(review, testUsers.create(UserRole.PLAYER), "Katılıyorum.");
		businessReply = testBusinesses.addReply(review, ownerA, "Teşekkürler.");

		ad = testAds.add(booking);
		adPosition = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 2);
		pendingRequest = testAds.addRequest(adPosition, JoinRequestStatus.PENDING);
		acceptedRequest = testAds.addRequest(adPosition, JoinRequestStatus.ACCEPTED);
		notificationId = jdbc.queryForObject("""
				INSERT INTO notifications (user_id, type, title, body, target_type, target_id)
				VALUES (?, 'BOOKING_CONFIRMED', 'Başlık', 'Metin', 'BOOKING', ?) RETURNING id""", Long.class,
				booking.getPlayer().getId(), booking.getId());

		Business businessB = testBusinesses.create();
		ownerB = businessB.getOwner();
		employeeB = testBusinesses.hire(businessB);
		otherPlayer = testUsers.create(UserRole.PLAYER);
	}

	@Test
	@DisplayName("B işletmesinin sahibi ve çalışanı, A işletmesinin sahasına ve rezervasyonuna dokunamaz (FR-10)")
	void rejectsOtherBusiness() throws Exception {
		assertRejected(otherBusinessAttempts());
	}

	@Test
	@DisplayName("B işletmesinin sahibi, A işletmesinin davetini ve çalışanını bulamaz (FR-10)")
	void hidesStaffOfOtherBusiness() throws Exception {
		assertRejected(staffAttempts());
	}

	@Test
	@DisplayName("Oyuncu, başka oyuncunun rezervasyonunu, ödemesini, ilanını ve isteğini bulamaz (FR-10)")
	void hidesRecordsOfOtherPlayer() throws Exception {
		assertRejected(otherPlayerAttempts());
	}

	@Test
	@DisplayName("İlana istek göndermiş oyuncu ilanı kapatamaz, istekleri cevaplayamaz (FR-10)")
	void rejectsRequesterActingAsAdOwner() throws Exception {
		assertRejected(requesterAttempts());
	}

	@Test
	@DisplayName("İlan sahibi, oyuncunun yerine isteği geri çekemez ve vazgeçemez; kendi ilanına istek atamaz (FR-10)")
	void rejectsAdOwnerActingAsRequester() throws Exception {
		assertRejected(adOwnerAttempts());
	}

	@Test
	@DisplayName("Kimse kendi yazdığını, sahip ve çalışan da işletme adına yazılanı şikâyet edemez (FR-10, FR-62)")
	void rejectsComplaintAboutOwnContent() throws Exception {
		assertRejected(ownContentAttempts());
	}

	@Test
	@DisplayName("Başkasının bildirimi okundu yapılamaz (FR-10)")
	void hidesNotificationOfOtherUser() throws Exception {
		assertRejected(notificationAttempts());
	}

	@Test
	@DisplayName("Kimlikle çalışan her adres, başkasının kaydıyla denenmiştir (FR-10)")
	void triesEveryAddressWithId() {
		List<Attempt> attempts = new ArrayList<>(otherBusinessAttempts());
		attempts.addAll(staffAttempts());
		attempts.addAll(otherPlayerAttempts());
		attempts.addAll(requesterAttempts());
		attempts.addAll(adOwnerAttempts());
		attempts.addAll(ownContentAttempts());
		attempts.addAll(notificationAttempts());
		Set<String> tried = new TreeSet<>(NOT_OWNED);
		for (Attempt attempt : attempts) {
			tried.add(attempt.address());
		}

		Set<String> addressesWithId = new TreeSet<>();
		for (AccessRule rule : new AccessRules().all()) {
			boolean onlyAdmin = rule.roles().equals(Set.of(UserRole.ADMIN));
			if (rule.pattern().contains("{") && !rule.open() && !onlyAdmin) {
				addressesWithId.add(rule.method() + " " + rule.pattern());
			}
		}

		assertThat(tried).containsAll(addressesWithId);
	}

	// Denenen istekler

	private List<Attempt> otherBusinessAttempts() {
		Long pitchId = pitch.getId();
		String startsAt = TurkeyTime.at(monday.plusDays(1), 18).toString();
		List<String> days = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			days.add("{\"dayOfWeek\": " + day + ", \"openHour\": 8, \"closeHour\": 23}");
		}

		List<Attempt> attempts = new ArrayList<>();
		for (User user : List.of(ownerB, employeeB)) {
			attempts.add(new Attempt(user, 403, "GET /api/business/pitches/{id}", null, pitchId));
			attempts.add(new Attempt(user, 403, "PUT /api/business/pitches/{id}", """
					{"name": "Başka Ad", "covered": false, "playersPerSide": 5, "hasShower": false,
					 "hasParking": false}""", pitchId));
			attempts.add(new Attempt(user, 403, "PUT /api/business/pitches/{id}/prices", """
					{"weekdayDay": 1, "weekdayEvening": 1, "weekendDay": 1, "weekendEvening": 1,
					 "eveningStartHour": 18}""", pitchId));
			attempts.add(new Attempt(user, 403, "GET /api/business/pitches/{id}/working-hours", null, pitchId));
			attempts.add(new Attempt(user, 403, "PUT /api/business/pitches/{id}/working-hours",
					"{\"validFrom\": null, \"days\": " + days + "}", pitchId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/publish", null, pitchId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/unpublish", null, pitchId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/photos", null, pitchId));
			attempts.add(new Attempt(user, 403, "DELETE /api/business/pitches/{id}/photos/{photoId}", null, pitchId,
					photoId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/photos/{photoId}/cover", null, pitchId,
					photoId));

			attempts.add(new Attempt(user, 403, "GET /api/pitches/{id}/calendar", null, pitchId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/closures", """
					{"startsAt": "%s", "hourCount": 1}""".formatted(startsAt), pitchId));
			attempts.add(new Attempt(user, 403, "DELETE /api/business/pitches/{id}/closures/{closureId}", null, pitchId,
					closureId));
			attempts.add(new Attempt(user, 403, "POST /api/business/pitches/{id}/phone-bookings", """
					{"startsAt": "%s", "customerName": "Örnek Müşteri", "customerPhone": "+905550000001"}"""
					.formatted(startsAt), pitchId));

			attempts.add(new Attempt(user, 403, "GET /api/bookings/{id}", null, booking.getId()));
			attempts.add(new Attempt(user, 403, "POST /api/bookings/{id}/staff-cancel", """
					{"reason": "Zemin bakımı"}""", booking.getId()));
			// Maçın başladığını da öğrenemez
			attempts.add(new Attempt(user, 403, "POST /api/bookings/{id}/staff-cancel", """
					{"reason": "Zemin bakımı"}""", playedBooking.getId()));

			attempts.add(new Attempt(user, 403, "POST /api/reviews/{id}/replies", """
					{"text": "Teşekkürler."}""", review.getId()));
			attempts.add(new Attempt(user, 403, "POST /api/reviews/{id}/complaints", """
					{"reason": "SPAM"}""", review.getId()));
			attempts.add(new Attempt(user, 403, "POST /api/replies/{id}/complaints", """
					{"reason": "SPAM"}""", playerReply.getId()));
		}
		return attempts;
	}

	private List<Attempt> staffAttempts() {
		return List.of(
				new Attempt(ownerB, 404, "POST /api/business/invitation-recipients/{id}/resend", null, recipientId),
				new Attempt(ownerB, 404, "POST /api/business/invitation-recipients/{id}/cancel", null, recipientId),
				new Attempt(ownerB, 404, "POST /api/business/employees/{id}/remove", null, employeeRecordId));
	}

	private List<Attempt> otherPlayerAttempts() {
		return List.of(
				new Attempt(otherPlayer, 404, "GET /api/bookings/{id}", null, booking.getId()),
				new Attempt(otherPlayer, 404, "POST /api/bookings/{id}/cancel", null, booking.getId()),
				new Attempt(otherPlayer, 404, "POST /api/bookings/{id}/review", """
						{"rating": 1, "comment": "Kötü."}""", playedBooking.getId()),
				new Attempt(otherPlayer, 404, "DELETE /api/bookings/{id}/hold", null, hold.getId()),
				new Attempt(otherPlayer, 404, "POST /api/bookings/{id}/payments", """
						{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "4111111111111111",
						 "expiry": "12/40", "cvv": "123"}""".formatted(UUID.randomUUID()), hold.getId()),
				new Attempt(otherPlayer, 404, "GET /api/bookings/{id}/payments/{requestId}", null, booking.getId(),
						paymentRequestId),
				// Kimlik adreste değil gövdededir
				new Attempt(otherPlayer, 404, "POST /api/ads", """
						{"bookingId": %d, "positions": [{"position": "FORWARD", "level": "BEGINNER", "neededCount": 1,
						 "feePerPerson": 0}]}""".formatted(booking.getId())),
				new Attempt(otherPlayer, 404, "POST /api/ads/{id}/close", null, ad.getId()),
				new Attempt(otherPlayer, 404, "POST /api/join-requests/{id}/withdraw", null, pendingRequest.getId()),
				new Attempt(otherPlayer, 404, "POST /api/join-requests/{id}/leave", null, acceptedRequest.getId()),
				new Attempt(otherPlayer, 404, "POST /api/join-requests/{id}/accept", null, pendingRequest.getId()),
				new Attempt(otherPlayer, 404, "POST /api/join-requests/{id}/reject", null, pendingRequest.getId()),
				new Attempt(otherPlayer, 404, "POST /api/join-requests/{id}/remove", null, acceptedRequest.getId()));
	}

	private List<Attempt> requesterAttempts() {
		User requester = pendingRequest.getPlayer();
		User participant = acceptedRequest.getPlayer();
		return List.of(
				new Attempt(requester, 404, "POST /api/ads/{id}/close", null, ad.getId()),
				new Attempt(participant, 404, "POST /api/ads/{id}/close", null, ad.getId()),
				new Attempt(requester, 404, "POST /api/join-requests/{id}/accept", null, pendingRequest.getId()),
				new Attempt(requester, 404, "POST /api/join-requests/{id}/reject", null, pendingRequest.getId()),
				new Attempt(participant, 404, "POST /api/join-requests/{id}/remove", null, acceptedRequest.getId()));
	}

	private List<Attempt> adOwnerAttempts() {
		User adOwner = booking.getPlayer();
		return List.of(
				new Attempt(adOwner, 404, "POST /api/join-requests/{id}/withdraw", null, pendingRequest.getId()),
				new Attempt(adOwner, 404, "POST /api/join-requests/{id}/leave", null, acceptedRequest.getId()),
				new Attempt(adOwner, 403, "POST /api/ads/{id}/requests", """
						{"positionId": %d}""".formatted(adPosition.getId()), ad.getId()));
	}

	private List<Attempt> ownContentAttempts() {
		String complaint = """
				{"reason": "SPAM"}""";
		return List.of(
				new Attempt(review.getBooking().getPlayer(), 403, "POST /api/reviews/{id}/complaints", complaint,
						review.getId()),
				new Attempt(playerReply.getAuthor(), 403, "POST /api/replies/{id}/complaints", complaint,
						playerReply.getId()),
				new Attempt(ownerA, 403, "POST /api/replies/{id}/complaints", complaint, businessReply.getId()),
				new Attempt(employeeA, 403, "POST /api/replies/{id}/complaints", complaint, businessReply.getId()),
				new Attempt(booking.getPlayer(), 403, "POST /api/ads/{id}/complaints", complaint, ad.getId()));
	}

	private List<Attempt> notificationAttempts() {
		return List.of(
				new Attempt(otherPlayer, 404, "POST /api/notifications/{id}/read", null, notificationId),
				new Attempt(ownerA, 404, "POST /api/notifications/{id}/read", null, notificationId));
	}

	// Yardımcılar

	/** Her istek beklenen kodla reddedilir ve veritabanı olduğu gibi kalır. */
	private void assertRejected(List<Attempt> attempts) throws Exception {
		for (Attempt attempt : attempts) {
			String name = attempt.user().getRole() + " " + attempt.address();
			List<String> before = summarizeTables();

			MockHttpServletResponse response = send(attempt);

			assertThat(response.getStatus()).as(name).isEqualTo(attempt.status());
			assertThat(response.getContentAsString()).as(name)
					.contains(attempt.status() == 403 ? "ACCESS_DENIED" : "NOT_FOUND");
			assertThat(summarizeTables()).as(name).isEqualTo(before);
		}
	}

	private MockHttpServletResponse send(Attempt attempt) throws Exception {
		String[] parts = attempt.address().split(" ");
		String url = parts[1];
		for (Object id : attempt.ids()) {
			url = url.replaceFirst("\\{[^}]+}", id.toString());
		}

		AbstractMockHttpServletRequestBuilder<?> request;
		if (url.endsWith("/photos")) {
			request = multipart(url)
					.file(new MockMultipartFile("file", "saha.jpg", "image/jpeg", TestPhotos.jpeg(200, 100)));
		} else {
			request = request(HttpMethod.valueOf(parts[0]), url);
		}
		if (attempt.body() != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(attempt.body());
		}
		return mvc.perform(request.header("Authorization", testUsers.login(attempt.user()))).andReturn().getResponse();
	}

	/** Her tablonun adı ve bütün satırlarının özeti. Oturum tablosu alınmaz; her istek yeni oturumla gelir. */
	private List<String> summarizeTables() {
		List<String> tables = jdbc.queryForList("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name <> 'sessions' ORDER BY table_name""", String.class);
		List<String> queries = new ArrayList<>();
		for (String table : tables) {
			queries.add("SELECT '%s ' || md5(coalesce(string_agg(t::text, ',' ORDER BY t::text), '')) FROM %s t"
					.formatted(table, table));
		}
		return jdbc.queryForList(String.join(" UNION ALL ", queries), String.class);
	}

}
