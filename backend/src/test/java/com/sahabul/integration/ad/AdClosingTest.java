package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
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
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
class AdClosingTest {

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

	private Pitch pitch;

	/** Oyuncunun salı 20:00'deki rezervasyonu. */
	private Booking booking;

	private User player;

	private PlayerAd ad;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar; ilan açıktır. */
	@BeforeEach
	void saveAd() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		booking = addPaidBooking(20);
		player = booking.getPlayer();
		ad = testAds.addWithForward(booking);
	}

	// Sahibinin kapatması

	@Test
	@DisplayName("Sahibi açık ilanı kapatır; kapanan ilanı yalnız kendisi görür (FR-55)")
	void ownerClosesAd() throws Exception {
		User otherPlayer = testUsers.create(UserRole.PLAYER);
		detail(otherPlayer).andExpect(status().isOk());

		close(player).andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(ad.getId()))
				.andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.closeReason").value("OWNER"));

		assertAd(ad, "CLOSED", "OWNER");
		detail(player).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
		detail(otherPlayer).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	@DisplayName("Sahibi dolmuş ilanı kapatır (FR-55)")
	void ownerClosesFullAd() throws Exception {
		jdbc.update("UPDATE player_ads SET status = 'FULL'");

		close(player).andExpect(status().isOk());

		assertAd(ad, "CLOSED", "OWNER");
	}

	@Test
	@DisplayName("Başkasının ve olmayan ilan kapatılamaz, 404 alır (FR-10)")
	void rejectsOtherPlayers() throws Exception {
		close(testUsers.create(UserRole.PLAYER)).andExpect(status().isNotFound());
		mvc.perform(post("/api/ads/0/close").header("Authorization", testUsers.login(player)))
				.andExpect(status().isNotFound());

		assertAd(ad, "OPEN", null);
	}

	@Test
	@DisplayName("Kapanmış ilanı yeniden kapatmak hata vermez ve nedenini değiştirmez (FR-55)")
	void keepsReasonOfClosedAd() throws Exception {
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'REMOVED'");

		close(player).andExpect(status().isOk()).andExpect(jsonPath("$.closeReason").value("REMOVED"));

		assertAd(ad, "CLOSED", "REMOVED");
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kalan ilan kapalı görünür, kaydına bir şey yazılmaz (FR-55)")
	void doesNotTouchExpiredAd() throws Exception {
		clock.set(slot(20).minusSeconds(29 * 60));

		close(player).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.closeReason").isEmpty());

		assertAd(ad, "OPEN", null);
		detail(testUsers.create(UserRole.PLAYER)).andExpect(status().isNotFound());
	}

	// Rezervasyonun iptali

	@Test
	@DisplayName("Oyuncu rezervasyonunu iptal edince ilanı kapanır (FR-55)")
	void closesWhenPlayerCancels() throws Exception {
		cancel(booking).andExpect(status().isOk());

		assertAd(ad, "CLOSED", "BOOKING_CANCELLED");
	}

	@Test
	@DisplayName("İşletme rezervasyonu iptal edince dolmuş ilan da kapanır (FR-55)")
	void closesWhenBusinessCancels() throws Exception {
		jdbc.update("UPDATE player_ads SET status = 'FULL'");

		mvc.perform(post("/api/bookings/" + booking.getId() + "/staff-cancel")
				.header("Authorization", testUsers.login(business.getOwner()))
				.contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Zemin bakımı\"}"))
				.andExpect(status().isOk());

		assertAd(ad, "CLOSED", "BOOKING_CANCELLED");
	}

	@Test
	@DisplayName("İptal yalnız o rezervasyonun açık ilanını kapatır; eskisinin nedeni kalır (FR-55)")
	void closesOnlyActiveAdOfBooking() throws Exception {
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");
		PlayerAd newAd = testAds.addWithForward(booking);
		PlayerAd otherAd = testAds.addWithForward(testBusinesses.addBooking(pitch, slot(21)));

		cancel(booking).andExpect(status().isOk());

		assertAd(ad, "CLOSED", "OWNER");
		assertAd(newAd, "CLOSED", "BOOKING_CANCELLED");
		assertAd(otherAd, "OPEN", null);
	}

	@Test
	@DisplayName("İlanı olmayan rezervasyon da iptal edilir (FR-41)")
	void cancelsBookingWithoutAd() throws Exception {
		Booking otherBooking = addPaidBooking(21);

		cancel(otherBooking).andExpect(status().isOk());

		assertAd(ad, "OPEN", null);
	}

	// Aynı anda gelen işlemler

	@Test
	@DisplayName("Rezervasyon iptal edilirken gelen ilan bekler, sonra 409 alır (FR-55)")
	void waitsForCancellation() throws Exception {
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update("""
						UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
							cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER'""", player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> open(booking));
				// Rezervasyonun satırı kilitli olduğu sürece ilan açılmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"));
		}
		assertThat(countActiveAds()).isZero();
	}

	@Test
	@DisplayName("Yönetici ilanı kaldırırken gelen kapatma bekler ve nedeni değiştirmez (FR-63)")
	void waitsForRemoval() throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'REMOVED'");
				Future<ResultActions> waitingRequest = executor.submit(() -> close(player));
				// İlanın satırı kilitli olduğu sürece kapatma sonuçlanmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isOk())
					.andExpect(jsonPath("$.closeReason").value("REMOVED"));
		}
		assertAd(ad, "CLOSED", "REMOVED");
	}

	@Test
	@DisplayName("Aynı anda kapatma, iptal ve açmadan sonra açık ilan kalmaz, hiçbiri 500 almaz (FR-55)")
	void leavesNoOpenAdAfterCancellation() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
			// Hangisinin önce işleneceği belli değildir; 12 ayrı rezervasyonda denenir
			for (int hour = 8; hour < 20; hour++) {
				Booking tried = addPaidBooking(hour);
				PlayerAd triedAd = testAds.addWithForward(tried);

				Future<ResultActions> closing = executor.submit(() -> close(tried.getPlayer(), triedAd));
				Future<ResultActions> cancellation = executor.submit(() -> cancel(tried));
				Future<ResultActions> opening = executor.submit(() -> open(tried));

				assertThat(statusOf(closing)).isEqualTo(200);
				assertThat(statusOf(cancellation)).isEqualTo(200);
				assertThat(statusOf(opening)).isIn(201, 409);
				assertThat(jdbc.queryForObject("""
						SELECT count(*) FROM player_ads WHERE booking_id = ? AND status <> 'CLOSED'""", Integer.class,
						tried.getId())).isZero();
			}
		}
	}

	// Yardımcılar

	/** Yeni bir oyuncunun salı günü için ödediği rezervasyon; iptal edilince iadesi yapılabilir. */
	private Booking addPaidBooking(int hour) {
		Booking paid = testBusinesses.addBooking(pitch, slot(hour));
		jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) VALUES (?, ?, 1500, 'SUCCEEDED')",
				paid.getId(), UUID.randomUUID());
		return paid;
	}

	private ResultActions close(User user) throws Exception {
		return close(user, ad);
	}

	private ResultActions close(User user, PlayerAd ad) throws Exception {
		return mvc.perform(post("/api/ads/" + ad.getId() + "/close").header("Authorization", testUsers.login(user)));
	}

	private ResultActions detail(User user) throws Exception {
		return mvc.perform(get("/api/ads/" + ad.getId()).header("Authorization", testUsers.login(user)));
	}

	private ResultActions cancel(Booking booking) throws Exception {
		return mvc.perform(post("/api/bookings/" + booking.getId() + "/cancel")
				.header("Authorization", testUsers.login(booking.getPlayer())));
	}

	private ResultActions open(Booking booking) throws Exception {
		return mvc.perform(post("/api/ads").header("Authorization", testUsers.login(booking.getPlayer()))
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"bookingId": %d, "positions": [
						  {"position": "FORWARD", "level": "ADVANCED", "neededCount": 1, "feePerPerson": 0}]}"""
						.formatted(booking.getId())));
	}

	private int statusOf(Future<ResultActions> response) throws Exception {
		return response.get(30, TimeUnit.SECONDS).andReturn().getResponse().getStatus();
	}

	private void assertAd(PlayerAd ad, String status, String closeReason) {
		assertThat(jdbc.queryForMap("SELECT status, close_reason FROM player_ads WHERE id = ?", ad.getId()))
				.containsEntry("status", status)
				.containsEntry("close_reason", closeReason);
	}

	private int countActiveAds() {
		return jdbc.queryForObject("SELECT count(*) FROM player_ads WHERE status <> 'CLOSED'", Integer.class);
	}

	/** Salı gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(tuesday, hour);
	}

}
