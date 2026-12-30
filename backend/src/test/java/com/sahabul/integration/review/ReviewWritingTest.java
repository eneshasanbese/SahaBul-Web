package com.sahabul.integration.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ReviewWritingTest {

	private static final String VALID_REVIEW = "{\"rating\": 4, \"comment\": \"Zemin iyi.\"}";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private User employee;

	private Pitch pitch;

	/** Pazartesi 20:00'de oynanmış maç. */
	private Booking booking;

	private User player;

	private LocalDate monday;

	/** Her test pazartesi 22:00'de başlar. */
	@BeforeEach
	void savePlayedMatch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(slot(22));
		business = testBusinesses.create();
		employee = testBusinesses.hire(business);
		pitch = testBusinesses.addPublishedPitch(business);
		booking = testBusinesses.addBooking(pitch, slot(20));
		player = booking.getPlayer();
	}

	// Değerlendirme

	@Test
	@DisplayName("Oyuncu oynadığı maçı değerlendirir, yorumun boşlukları atılır (FR-45)")
	void reviewsPlayedMatch() throws Exception {
		review(player, booking, "{\"rating\": 4, \"comment\": \"  Zemin iyi. \"}").andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(booking.getId()))
				.andExpect(jsonPath("$.reviewable").value(false))
				.andExpect(jsonPath("$.review.authorName").value(player.getFullName()))
				.andExpect(jsonPath("$.review.rating").value(4))
				.andExpect(jsonPath("$.review.comment").value("Zemin iyi."))
				.andExpect(jsonPath("$.review.replies", hasSize(0)));

		assertThat(jdbc.queryForObject("SELECT comment FROM reviews WHERE booking_id = ?", String.class,
				booking.getId())).isEqualTo("Zemin iyi.");
	}

	@Test
	@DisplayName("Yazılan yorum sahanın yorumlarında ve ortalamasında görünür (FR-46)")
	void showsReviewOnPitch() throws Exception {
		testBusinesses.addReview(pitch, 5);

		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());

		mvc.perform(get("/api/pitches/" + pitch.getId() + "/reviews")).andExpect(status().isOk())
				.andExpect(jsonPath("$.averageRating").value(4.5))
				.andExpect(jsonPath("$.reviewCount").value(2))
				.andExpect(jsonPath("$.reviews.items[*].comment",
						containsInAnyOrder("Zemin iyi.", "Zemin çok iyi.")));
	}

	@Test
	@DisplayName("Değerlendirme hakkı maç bitince kartta ve ayrıntıda çıkar, yorum yazılınca biter (FR-45)")
	void showsRightAndRating() throws Exception {
		clock.set(slot(21).minusSeconds(60));
		firstCard("UPCOMING").andExpect(jsonPath("$.items[0].reviewable").value(false));
		detail(player, booking).andExpect(jsonPath("$.reviewable").value(false));

		clock.set(slot(21));
		firstCard("PAST").andExpect(jsonPath("$.items[0].reviewable").value(true))
				.andExpect(jsonPath("$.items[0].rating").isEmpty());
		detail(player, booking).andExpect(jsonPath("$.reviewable").value(true))
				.andExpect(jsonPath("$.review").isEmpty());

		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());
		firstCard("PAST").andExpect(jsonPath("$.items[0].reviewable").value(false))
				.andExpect(jsonPath("$.items[0].rating").value(4));
		detail(player, booking).andExpect(jsonPath("$.reviewable").value(false))
				.andExpect(jsonPath("$.review.rating").value(4));
	}

	@Test
	@DisplayName("Oyuncu rezervasyonunda yorumunu cevaplarıyla görür (FR-46)")
	void showsRepliesInBooking() throws Exception {
		Review review = testBusinesses.addReview(pitch, 5);
		testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");

		detail(review.getBooking().getPlayer(), review.getBooking())
				.andExpect(jsonPath("$.review.id").value(review.getId()))
				.andExpect(jsonPath("$.review.replies", hasSize(1)))
				.andExpect(jsonPath("$.review.replies[0].text").value("Teşekkür ederiz."))
				.andExpect(jsonPath("$.review.replies[0].authorName").value(business.getName()));
	}

	@Test
	@DisplayName("Kartlardaki puanlar kendi rezervasyonlarına aittir (FR-45)")
	void matchesRatingsWithBookings() throws Exception {
		Booking earlier = testBusinesses.addBooking(pitch, slot(18));
		earlier.setPlayer(player);
		bookingRepository.save(earlier);
		addReview(earlier, 2);

		firstCard("PAST").andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.items[0].id").value(booking.getId()))
				.andExpect(jsonPath("$.items[0].rating").isEmpty())
				.andExpect(jsonPath("$.items[0].reviewable").value(true))
				.andExpect(jsonPath("$.items[1].rating").value(2))
				.andExpect(jsonPath("$.items[1].reviewable").value(false));
	}

	@Test
	@DisplayName("Sahip ve çalışan rezervasyon ayrıntısında yorum ve değerlendirme hakkı görmez (FR-45)")
	void hidesReviewFromStaff() throws Exception {
		detail(employee, booking).andExpect(jsonPath("$.reviewable").value(false));
		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());

		for (User user : List.of(business.getOwner(), employee)) {
			detail(user, booking).andExpect(status().isOk())
					.andExpect(jsonPath("$.review").isEmpty())
					.andExpect(jsonPath("$.reviewable").value(false));
		}
	}

	@Test
	@DisplayName("Saha yayından kalksa ve sahibi askıya alınsa da oynanan maç değerlendirilir (FR-45)")
	void reviewsMatchOnHiddenPitch() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", business.getOwner().getId());

		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());
	}

	// Değerlendirilemeyen rezervasyon

	@Test
	@DisplayName("Gelecek, süren ve iptal edilmiş rezervasyon değerlendirilemez (FR-45)")
	void rejectsUnplayedMatch() throws Exception {
		clock.set(slot(19));
		assertNotAllowed();

		clock.set(slot(21).minusSeconds(60));
		assertNotAllowed();

		clock.set(slot(22));
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER'""", player.getId());
		assertNotAllowed();

		assertThat(countReviews()).isZero();
	}

	@Test
	@DisplayName("Ayrılmış, süresi dolmuş, telefonla girilmiş ve başkasının rezervasyonu 404 alır (FR-10)")
	void hidesOtherBookings() throws Exception {
		Booking phoneBooking = testBusinesses.addPhoneBooking(pitch, slot(19));

		review(player, phoneBooking, VALID_REVIEW).andExpect(status().isNotFound());
		review(testUsers.create(UserRole.PLAYER), booking, VALID_REVIEW).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		for (String status : List.of("HELD", "EXPIRED")) {
			jdbc.update("UPDATE bookings SET status = ? WHERE id = ?", status, booking.getId());
			review(player, booking, VALID_REVIEW).andExpect(status().isNotFound());
		}

		assertThat(countReviews()).isZero();
	}

	@Test
	@DisplayName("Değerlendirmeyi yalnız oyuncu yazar, girişsiz istek 401 alır (FR-10)")
	void allowsOnlyPlayer() throws Exception {
		for (User user : List.of(business.getOwner(), employee, testUsers.create(UserRole.ADMIN))) {
			review(user, booking, VALID_REVIEW).andExpect(status().isForbidden());
		}
		mvc.perform(post("/api/bookings/" + booking.getId() + "/review").contentType(MediaType.APPLICATION_JSON)
				.content(VALID_REVIEW)).andExpect(status().isUnauthorized());
	}

	// Doğrulama

	@ParameterizedTest
	@ValueSource(ints = {0, 6})
	@DisplayName("Puan 1 ile 5 arasındadır (FR-45)")
	void limitsRating(int rating) throws Exception {
		review(player, booking, "{\"rating\": " + rating + ", \"comment\": \"Zemin iyi.\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("rating"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Puan 1 ile 5 arasında olmalı."));
	}

	@Test
	@DisplayName("1 ve 5 puan verilebilir (FR-45)")
	void acceptsLowestAndHighestRating() throws Exception {
		Booking earlier = testBusinesses.addBooking(pitch, slot(18));

		review(player, booking, "{\"rating\": 1, \"comment\": \"Zemin kötü.\"}").andExpect(status().isCreated());
		review(earlier.getPlayer(), earlier, "{\"rating\": 5, \"comment\": \"Zemin iyi.\"}")
				.andExpect(status().isCreated());
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   "})
	@DisplayName("Yorum boş olamaz (FR-45)")
	void needsComment(String comment) throws Exception {
		review(player, booking, "{\"rating\": 4, \"comment\": \"" + comment + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("comment"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Yorumunu yaz."));
	}

	@Test
	@DisplayName("Puan ve yorum birlikte eksikse ikisi de bildirilir (FR-45)")
	void reportsBothMissingFields() throws Exception {
		review(player, booking, "{}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[*].message", containsInAnyOrder("Puan seç.", "Yorumunu yaz.")));

		assertThat(countReviews()).isZero();
	}

	@Test
	@DisplayName("Yorum en çok 500 karakterdir (FR-45)")
	void limitsComment() throws Exception {
		review(player, booking, "{\"rating\": 4, \"comment\": \"" + "ğ".repeat(501) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Yorum en çok 500 karakter olabilir."));
		review(player, booking, "{\"rating\": 4, \"comment\": \"" + "ğ".repeat(500) + "\"}")
				.andExpect(status().isCreated());
	}

	// Tek değerlendirme

	@Test
	@DisplayName("Aynı maç ikinci kez değerlendirilemez, ilk yorum değişmez (FR-45)")
	void rejectsSecondReview() throws Exception {
		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());

		review(player, booking, "{\"rating\": 1, \"comment\": \"Fikrim değişti.\"}").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"))
				.andExpect(jsonPath("$.detail").value("Bu rezervasyonu zaten değerlendirdin."));

		detail(player, booking).andExpect(jsonPath("$.review.rating").value(4));
	}

	@Test
	@DisplayName("Aynı anda gelen 8 değerlendirmeden yalnız biri yazılır (FR-45)")
	void savesOneOfSimultaneousReviews() throws Exception {
		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> resultOf(review(player, booking, VALID_REVIEW))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("201");
		assertThat(results).filteredOn("409 ALREADY_REVIEWED"::equals).hasSize(7);
		assertThat(countReviews()).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isEqualTo(1);
	}

	@Test
	@DisplayName("Yorumu kaldırılan oyuncu yenisini yazamaz; kartta ve ayrıntıda puan da hak da yoktur (FR-63)")
	void keepsRemovedReviewClosed() throws Exception {
		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());
		jdbc.update("UPDATE reviews SET removed_at = now()");

		review(player, booking, VALID_REVIEW).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"));

		firstCard("PAST").andExpect(jsonPath("$.items[0].rating").isEmpty())
				.andExpect(jsonPath("$.items[0].reviewable").value(false));
		detail(player, booking).andExpect(jsonPath("$.review").isEmpty())
				.andExpect(jsonPath("$.reviewable").value(false));
	}

	// Bildirim ve sorgu sayısı

	@Test
	@DisplayName("Yeni yorum yalnız sahibe bildirilir (FR-58)")
	void notifiesOnlyOwner() throws Exception {
		review(player, booking, VALID_REVIEW).andExpect(status().isCreated());

		Long reviewId = jdbc.queryForObject("SELECT id FROM reviews", Long.class);
		assertThat(jdbc.queryForMap("SELECT user_id, type, target_id, body FROM notifications"))
				.containsEntry("user_id", business.getOwner().getId())
				.containsEntry("type", "NEW_REVIEW")
				.containsEntry("target_id", reviewId)
				.containsEntry("body", "A Sahası");
	}

	@Test
	@DisplayName("Değerlendirilmiş rezervasyon sayısı artınca listenin sorgu sayısı artmaz (FR-31)")
	void usesSameQueryCount() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		String login = testUsers.login(player);
		addReview(booking, 4);
		addReviewedBookings(2);
		// İlk istek oturumun son kullanım zamanını da yazar; sayıma girmez
		pastBookings(login);

		statistics.clear();
		pastBookings(login).andExpect(jsonPath("$.items", hasSize(3)));
		long queriesForThree = statistics.getPrepareStatementCount();
		addReviewedBookings(6);
		statistics.clear();
		pastBookings(login).andExpect(jsonPath("$.items", hasSize(9)));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForThree);
	}

	// Yardımcılar

	private ResultActions review(User user, Booking booking, String body) throws Exception {
		return mvc.perform(post("/api/bookings/" + booking.getId() + "/review")
				.header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions detail(User user, Booking booking) throws Exception {
		return mvc.perform(get("/api/bookings/" + booking.getId()).header("Authorization", testUsers.login(user)));
	}

	/** Oyuncunun verilen sekmesi; testlerde sınanan rezervasyon ilk karttır. */
	private ResultActions firstCard(String tab) throws Exception {
		return mvc.perform(get("/api/bookings?tab=" + tab).header("Authorization", testUsers.login(player)))
				.andExpect(status().isOk());
	}

	private ResultActions pastBookings(String login) throws Exception {
		return mvc.perform(get("/api/bookings?tab=PAST").header("Authorization", login));
	}

	private void assertNotAllowed() throws Exception {
		review(player, booking, VALID_REVIEW).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("REVIEW_NOT_ALLOWED"))
				.andExpect(jsonPath("$.detail").value("Bu rezervasyon değerlendirilemez."));
	}

	/** Oyuncunun, her biri başka işletmede oynanmış ve değerlendirilmiş maçları. */
	private void addReviewedBookings(int count) {
		for (int i = 0; i < count; i++) {
			Pitch otherPitch = testBusinesses.addPublishedPitch(testBusinesses.create());
			Booking other = testBusinesses.addBooking(otherPitch, slot(18));
			other.setPlayer(player);
			addReview(bookingRepository.save(other), 4);
		}
	}

	private void addReview(Booking booking, int rating) {
		jdbc.update("INSERT INTO reviews (booking_id, rating, comment) VALUES (?, ?, 'Zemin iyi.')", booking.getId(),
				rating);
	}

	private int countReviews() {
		return jdbc.queryForObject("SELECT count(*) FROM reviews", Integer.class);
	}

	/** "201" veya hata kodu varsa "409 ALREADY_REVIEWED" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

	/** Pazartesi gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(monday, hour);
	}

}
