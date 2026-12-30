package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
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
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class AdOpeningTest {

	/** Geçerli bir satır: 2 forvet, iyi seviye, kişi başı 150 TL. */
	private static final String FORWARD = row("\"FORWARD\"", "\"ADVANCED\"", "2", "150");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestAds testAds;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private User employee;

	private Pitch pitch;

	/** Oyuncunun pazartesi 20:00'deki rezervasyonu. */
	private Booking booking;

	private User player;

	private LocalDate monday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveBooking() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(slot(12));
		business = testBusinesses.create();
		employee = testBusinesses.hire(business);
		pitch = testBusinesses.addPublishedPitch(business);
		booking = testBusinesses.addBooking(pitch, slot(20));
		player = booking.getPlayer();
	}

	// Açma

	@Test
	@DisplayName("Oyuncu üç satırlı ilan açar; satırlar sırasını korur, ücret 0 olabilir (FR-48, FR-49)")
	void opensAd() throws Exception {
		String goalkeeper = row("\"GOALKEEPER\"", "\"INTERMEDIATE\"", "1", "0");
		String any = row("\"ANY\"", "\"BEGINNER\"", "10", "99.50");

		open(ad("\"  Erken gelin. \"", goalkeeper, FORWARD, any)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.own").value(true))
				.andExpect(jsonPath("$.ownerName").value(player.getFullName()))
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.closeReason").isEmpty())
				.andExpect(jsonPath("$.businessName").value("Örnek Halı Saha"))
				.andExpect(jsonPath("$.pitchName").value("A Sahası"))
				.andExpect(jsonPath("$.districtName").value(business.getDistrict().getName()))
				.andExpect(jsonPath("$.provinceName").isNotEmpty())
				.andExpect(jsonPath("$.startsAt").value(slot(20).toString()))
				.andExpect(jsonPath("$.note").value("Erken gelin."))
				.andExpect(jsonPath("$.positions[*].position", contains("GOALKEEPER", "FORWARD", "ANY")))
				.andExpect(jsonPath("$.positions[*].level", contains("INTERMEDIATE", "ADVANCED", "BEGINNER")))
				.andExpect(jsonPath("$.positions[*].neededCount", contains(1, 2, 10)))
				.andExpect(jsonPath("$.positions[*].openCount", contains(1, 2, 10)))
				.andExpect(jsonPath("$.positions[0].feePerPerson").value(0))
				.andExpect(jsonPath("$.positions[1].feePerPerson").value(150))
				.andExpect(jsonPath("$.positions[2].feePerPerson").value(99.5));
	}

	@Test
	@DisplayName("Not isteğe bağlıdır; yalnız boşluk yazılırsa not yoktur (FR-48)")
	void acceptsAdWithoutNote() throws Exception {
		open(ad("\"   \"", FORWARD)).andExpect(status().isCreated()).andExpect(jsonPath("$.note").isEmpty());

		assertThat(jdbc.queryForList("SELECT note FROM player_ads", String.class)).containsExactly((String) null);
	}

	@Test
	@DisplayName("5 satır ve 500 karakterlik not kabul edilir (FR-48)")
	void acceptsLargestAd() throws Exception {
		String note = "\"" + "ğ".repeat(500) + "\"";

		open(ad(note, FORWARD, FORWARD, FORWARD, FORWARD, FORWARD)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.positions", hasSize(5)));
	}

	// Doğrulama

	@Test
	@DisplayName("Rezervasyon ve en az bir satır zorunludur (FR-48)")
	void needsBookingAndRow() throws Exception {
		open("{}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("bookingId", "positions")))
				.andExpect(jsonPath("$.fieldErrors[*].message",
						containsInAnyOrder("Bir rezervasyon seç.", "En az bir oyuncu satırı ekle.")));
		assertInvalid(ad("null"), "positions", "En az bir oyuncu satırı ekle.");
		assertInvalid(ad("null", "null"), "positions[0]", "En az bir oyuncu satırı ekle.");
	}

	@Test
	@DisplayName("İlanda en çok 5 satır, notta en çok 500 karakter olur (FR-48)")
	void limitsRowsAndNote() throws Exception {
		assertInvalid(ad("null", FORWARD, FORWARD, FORWARD, FORWARD, FORWARD, FORWARD), "positions",
				"Bir ilanda en çok 5 satır olur.");
		assertInvalid(ad("\"" + "ğ".repeat(501) + "\"", FORWARD), "note", "Not en çok 500 karakter olabilir.");
	}

	@Test
	@DisplayName("Satırın eksik alanları, satırın sırasıyla bildirilir (FR-48)")
	void reportsMissingFieldsOfRow() throws Exception {
		open(ad("null", FORWARD, "{}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[*].field",
						containsInAnyOrder("positions[1].position", "positions[1].level", "positions[1].neededCount",
								"positions[1].feePerPerson")))
				.andExpect(jsonPath("$.fieldErrors[*].message", containsInAnyOrder("Mevki seç.", "Seviye seç.",
						"Kaç kişi aradığını yaz.", "Ücreti yaz. Ücretsizse 0 yaz.")));
	}

	@ParameterizedTest
	@CsvSource({"0", "11"})
	@DisplayName("Bir satırda 1 ile 10 arası kişi aranır (FR-48)")
	void limitsNeededCount(String count) throws Exception {
		assertInvalid(ad("null", row("\"FORWARD\"", "\"ADVANCED\"", count, "150")), "positions[0].neededCount",
				"Kişi sayısı 1 ile 10 arasında olmalı.");
	}

	@ParameterizedTest
	@CsvSource({"-1", "10.125", "123456789"})
	@DisplayName("Ücret eksi, 3 kuruş haneli veya 9 haneli olamaz (FR-49)")
	void limitsFee(String fee) throws Exception {
		assertInvalid(ad("null", FORWARD, row("\"FORWARD\"", "\"ADVANCED\"", "1", fee)), "positions[1].feePerPerson",
				"Geçerli bir ücret yaz.");
	}

	@Test
	@DisplayName("Tanınmayan mevki 400 alır")
	void rejectsUnknownPosition() throws Exception {
		open(ad("null", row("\"COACH\"", "\"ADVANCED\"", "1", "0"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	// İlan açılamayan rezervasyon

	@Test
	@DisplayName("Başkasının, telefonla girilmiş, ayrılmış ve süresi dolmuş rezervasyon 404 alır (FR-10)")
	void hidesOtherBookings() throws Exception {
		Booking otherBooking = testBusinesses.addBooking(pitch, slot(21));
		Booking phoneBooking = testBusinesses.addPhoneBooking(pitch, slot(22));

		open(ad(otherBooking.getId(), "null", FORWARD)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		open(ad(phoneBooking.getId(), "null", FORWARD)).andExpect(status().isNotFound());
		for (String status : List.of("HELD", "EXPIRED")) {
			jdbc.update("UPDATE bookings SET status = ? WHERE id = ?", status, booking.getId());
			open(ad("null", FORWARD)).andExpect(status().isNotFound());
		}

		assertThat(countAds()).isZero();
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyona ilan açılamaz (FR-48)")
	void rejectsCancelledBooking() throws Exception {
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER'""", player.getId());

		open(ad("null", FORWARD)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"));
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kaldıysa veya maç oynandıysa ilan açılamaz (FR-55)")
	void rejectsLateAd() throws Exception {
		for (Instant now : List.of(minutesBeforeMatch(29), slot(22))) {
			clock.set(now);
			open(ad("null", FORWARD)).andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.code").value("AD_WINDOW_CLOSED"))
					.andExpect(jsonPath("$.detail").value("Maça 30 dakikadan az kaldığı için ilan açılamaz."));
		}
		assertThat(countAds()).isZero();

		clock.set(minutesBeforeMatch(31));
		open(ad("null", FORWARD)).andExpect(status().isCreated());
	}

	// Tek açık ilan

	@Test
	@DisplayName("Açık veya dolmuş ilan varken ikincisi açılamaz, kapanınca açılır (FR-48)")
	void allowsOneOpenAd() throws Exception {
		open(ad("null", FORWARD)).andExpect(status().isCreated());

		open(ad("null", FORWARD)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("AD_ALREADY_OPEN"))
				.andExpect(jsonPath("$.detail").value("Bu rezervasyonun zaten açık bir ilanı var."));
		jdbc.update("UPDATE player_ads SET status = 'FULL'");
		open(ad("null", FORWARD)).andExpect(status().isConflict());

		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");
		open(ad("null", FORWARD)).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Aynı anda gelen 8 ilandan yalnız biri açılır (FR-48)")
	void savesOneOfSimultaneousAds() throws Exception {
		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> resultOf(open(ad("null", FORWARD, FORWARD)))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("201");
		assertThat(results).filteredOn("409 AD_ALREADY_OPEN"::equals).hasSize(7);
		assertThat(countAds()).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM ad_positions", Integer.class)).isEqualTo(2);
	}

	@Test
	@DisplayName("Oyuncu askıya alınırken gelen ilan bekler, sonra 401 alır (FR-61)")
	void rejectsPlayerWhoWasSuspended() throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> open(ad("null", FORWARD)));
				// Oyuncunun satırı kilitli olduğu sürece istek sonuçlanmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		}
		assertThat(countAds()).isZero();
	}

	// Rezervasyondaki ilan bilgisi

	@Test
	@DisplayName("Rezervasyonun kartı ve ayrıntısı ilanın durumunu gösterir (FR-48)")
	void showsAdInBooking() throws Exception {
		assertBookingWithoutAd(true);

		PlayerAd ad = testAds.add(booking);
		AdPosition forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 2);
		testAds.addPosition(ad, PlayerPosition.GOALKEEPER, PlayerLevel.BEGINNER, 1);
		for (JoinRequestStatus status : JoinRequestStatus.values()) {
			testAds.addRequest(forward, status);
		}
		// Yedi istekten yalnız kabul edilen, üç yerden birini doldurur
		assertBookingWithAd(ad, "OPEN", 2);

		jdbc.update("UPDATE player_ads SET status = 'FULL'");
		assertBookingWithAd(ad, "FULL", 2);

		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");
		assertBookingWithoutAd(true);
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kalınca rezervasyonda ne ilan ne ilan açma hakkı görünür (FR-55)")
	void hidesExpiredAdInBooking() throws Exception {
		testAds.addWithForward(booking);

		clock.set(minutesBeforeMatch(29));

		assertBookingWithoutAd(false);
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyonda ilan açma hakkı yoktur (FR-48)")
	void hidesRightOfCancelledBooking() throws Exception {
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER'""", player.getId());

		bookingDetail(player).andExpect(jsonPath("$.adAllowed").value(false));
	}

	@Test
	@DisplayName("Sahip, çalışan ve yönetici rezervasyonda ilan bilgisi görmez (FR-10)")
	void hidesAdFromStaff() throws Exception {
		for (User user : staff()) {
			bookingDetail(user).andExpect(status().isOk()).andExpect(jsonPath("$.adAllowed").value(false));
		}
		testAds.addWithForward(booking);
		for (User user : staff()) {
			bookingDetail(user).andExpect(jsonPath("$.ad").isEmpty())
					.andExpect(jsonPath("$.adAllowed").value(false));
		}
	}

	// Yetki

	@Test
	@DisplayName("İlan adreslerini yalnız oyuncu kullanır, girişsiz istek 401 alır (FR-10)")
	void allowsOnlyPlayers() throws Exception {
		PlayerAd ad = testAds.addWithForward(booking);
		List<String> addresses = List.of("/api/ads", "/api/ads/mine", "/api/ads/" + ad.getId());

		for (User user : staff()) {
			String login = testUsers.login(user);
			for (String address : addresses) {
				mvc.perform(get(address).header("Authorization", login)).andExpect(status().isForbidden());
			}
			mvc.perform(post("/api/ads").header("Authorization", login).contentType(MediaType.APPLICATION_JSON)
					.content(ad("null", FORWARD))).andExpect(status().isForbidden());
			mvc.perform(post("/api/ads/" + ad.getId() + "/close").header("Authorization", login))
					.andExpect(status().isForbidden());
		}
		for (String address : addresses) {
			mvc.perform(get(address)).andExpect(status().isUnauthorized());
		}
		mvc.perform(post("/api/ads").contentType(MediaType.APPLICATION_JSON).content(ad("null", FORWARD)))
				.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/ads/" + ad.getId() + "/close")).andExpect(status().isUnauthorized());
	}

	// Yardımcılar

	/** Satırın JSON'u; değerler olduğu gibi yazılır. */
	private static String row(String position, String level, String neededCount, String fee) {
		return """
				{"position": %s, "level": %s, "neededCount": %s, "feePerPerson": %s}"""
				.formatted(position, level, neededCount, fee);
	}

	private String ad(String note, String... rows) {
		return ad(booking.getId(), note, rows);
	}

	private String ad(Long bookingId, String note, String... rows) {
		return """
				{"bookingId": %d, "note": %s, "positions": [%s]}"""
				.formatted(bookingId, note, String.join(", ", rows));
	}

	private ResultActions open(String body) throws Exception {
		return mvc.perform(post("/api/ads").header("Authorization", testUsers.login(player))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private void assertInvalid(String body, String field, String message) throws Exception {
		open(body).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value(field))
				.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
	}

	private ResultActions bookingDetail(User user) throws Exception {
		return mvc.perform(get("/api/bookings/" + booking.getId()).header("Authorization", testUsers.login(user)));
	}

	private ResultActions upcomingBookings() throws Exception {
		return mvc.perform(get("/api/bookings").header("Authorization", testUsers.login(player)))
				.andExpect(jsonPath("$.items", hasSize(1)));
	}

	private void assertBookingWithAd(PlayerAd ad, String status, int openCount) throws Exception {
		upcomingBookings().andExpect(jsonPath("$.items[0].adStatus").value(status));
		bookingDetail(player).andExpect(jsonPath("$.ad.id").value(ad.getId()))
				.andExpect(jsonPath("$.ad.status").value(status))
				.andExpect(jsonPath("$.ad.openCount").value(openCount))
				.andExpect(jsonPath("$.adAllowed").value(false));
	}

	private void assertBookingWithoutAd(boolean adAllowed) throws Exception {
		upcomingBookings().andExpect(jsonPath("$.items[0].adStatus").isEmpty());
		bookingDetail(player).andExpect(jsonPath("$.ad").isEmpty())
				.andExpect(jsonPath("$.adAllowed").value(adAllowed));
	}

	private List<User> staff() {
		return List.of(business.getOwner(), employee, testUsers.create(UserRole.ADMIN));
	}

	private int countAds() {
		return jdbc.queryForObject("SELECT count(*) FROM player_ads", Integer.class);
	}

	/** "201" veya hata kodu varsa "409 AD_ALREADY_OPEN" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

	private Instant minutesBeforeMatch(int minutes) {
		return slot(20).minusSeconds(minutes * 60L);
	}

	/** Pazartesi gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(monday, hour);
	}

}
