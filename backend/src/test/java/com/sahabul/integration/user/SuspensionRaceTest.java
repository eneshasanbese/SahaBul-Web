package com.sahabul.integration.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class,
		TestInvitations.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class SuspensionRaceTest {

	private static final String PASSWORD = "parola12";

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
	private TestInvitations testInvitations;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private final ExecutorService executor = Executors.newFixedThreadPool(5);

	private String adminLogin;

	private Business business;

	private Pitch pitch;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveBusiness() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		adminLogin = testUsers.login(testUsers.create(UserRole.ADMIN));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@AfterEach
	void stopThreads() {
		executor.shutdownNow();
	}

	@Test
	@DisplayName("Askı, ilanları kilitleyen işlemi bekler; o sırada kabul edilen istek ve kapatılan ilan değişmez (FR-71)")
	void waitsForAdLock() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		AdPosition ownRow = addAd(player, slot(18));
		AdPosition otherRow = addAd(testUsers.create(UserRole.PLAYER), slot(20));
		JoinRequest request = testAds.addRequest(otherRow, player, JoinRequestStatus.PENDING);

		Future<Integer> suspension = transactions.execute(transaction -> {
			jdbc.queryForList("SELECT id FROM player_ads ORDER BY id FOR UPDATE");
			Future<Integer> waiting = executor.submit(() -> suspend(player));
			assertThrows(TimeoutException.class, () -> waiting.get(1, TimeUnit.SECONDS));
			jdbc.update("UPDATE join_requests SET status = 'ACCEPTED' WHERE id = ?", request.getId());
			jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER' WHERE id = ?",
					ownRow.getAd().getId());
			return waiting;
		});

		assertThat(suspension.get(10, TimeUnit.SECONDS)).isEqualTo(200);
		assertThat(jdbc.queryForObject("SELECT status FROM join_requests", String.class)).isEqualTo("ACCEPTED");
		assertThat(jdbc.queryForObject("SELECT close_reason FROM player_ads WHERE id = ?", String.class,
				ownRow.getAd().getId())).isEqualTo("OWNER");
	}

	@Test
	@DisplayName("Aynı anda gelen askı ve ilan açmadan sonra oyuncunun açık ilanı kalmaz (FR-71)")
	void leavesNoOpenAd() throws Exception {
		// Hangisinin önce işleneceği belli değildir; 8 ayrı oyuncuda denenir
		for (int hour = 10; hour < 18; hour++) {
			Booking booking = testBusinesses.addBooking(pitch, slot(hour));
			User player = booking.getPlayer();
			String login = testUsers.login(player);

			Future<Integer> suspension = executor.submit(() -> suspend(player));
			Future<Integer> opening = executor.submit(() -> send(login, "/api/ads", """
					{"bookingId": %d, "positions": [{"position": "FORWARD", "level": "ADVANCED", "neededCount": 1,
					 "feePerPerson": 0}]}""".formatted(booking.getId())));

			assertThat(statusOf(suspension)).isEqualTo(200);
			assertThat(statusOf(opening)).isIn(201, 401);
			assertThat(countOpenAds()).isZero();
		}
	}

	@Test
	@DisplayName("Aynı anda gelen askı ve girişten sonra kişinin oturumu kalmaz (FR-61)")
	void leavesNoSessionAfterLogin() throws Exception {
		String passwordHash = passwordEncoder.encode(PASSWORD);
		for (int i = 0; i < 8; i++) {
			User player = testUsers.create(UserRole.PLAYER);
			jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", passwordHash, player.getId());

			Future<Integer> login = executor.submit(() -> login(player));
			Future<Integer> suspension = executor.submit(() -> suspend(player));

			assertThat(statusOf(suspension)).isEqualTo(200);
			assertThat(statusOf(login)).isLessThan(500);
			assertThat(countSessions(player)).isZero();
		}
	}

	@Test
	@DisplayName("Birbirinin ilanına istek gönderen iki oyuncu aynı anda askıya alınınca hiçbir işlem 500 almaz (FR-71)")
	void suspendsPlayersWithMutualRequests() throws Exception {
		for (int hour = 10; hour < 18; hour++) {
			User first = testUsers.create(UserRole.PLAYER);
			User second = testUsers.create(UserRole.PLAYER);
			AdPosition firstRow = addAd(first, slot(hour));
			// İkinci oyuncunun ilanı ertesi gün, aynı saattedir
			AdPosition secondRow = addAd(second, TurkeyTime.at(tuesday.plusDays(1), hour));
			testAds.addRequest(firstRow, second, JoinRequestStatus.PENDING);
			testAds.addRequest(secondRow, first, JoinRequestStatus.PENDING);
			JoinRequest toFirst = testAds.addRequest(firstRow, JoinRequestStatus.PENDING);
			JoinRequest toSecond = testAds.addRequest(secondRow, JoinRequestStatus.PENDING);
			String firstLogin = testUsers.login(first);
			String secondLogin = testUsers.login(second);
			String newPlayerLogin = testUsers.login(testUsers.create(UserRole.PLAYER));

			List<Future<Integer>> responses = List.of(
					executor.submit(() -> suspend(first)),
					executor.submit(() -> suspend(second)),
					executor.submit(() -> send(firstLogin, "/api/join-requests/" + toFirst.getId() + "/accept", "")),
					executor.submit(() -> send(secondLogin, "/api/join-requests/" + toSecond.getId() + "/accept", "")),
					executor.submit(() -> send(newPlayerLogin, "/api/ads/" + firstRow.getAd().getId() + "/requests",
							"{\"positionId\": " + firstRow.getId() + "}")));

			for (Future<Integer> response : responses) {
				assertThat(statusOf(response)).isLessThan(500);
			}
			assertThat(countOpenAds()).isZero();
			assertThat(jdbc.queryForObject("SELECT count(*) FROM join_requests WHERE status = 'PENDING'",
					Integer.class)).isZero();
		}
	}

	@Test
	@DisplayName("Aynı anda gelen askı ve rezervasyon iptalinden sonra bekleyen oyuncuya tek bildirim gider (FR-58, FR-71)")
	void notifiesOnce() throws Exception {
		String ownerLogin = testUsers.login(business.getOwner());
		for (int hour = 10; hour < 18; hour++) {
			User player = testUsers.create(UserRole.PLAYER);
			AdPosition row = addAd(player, slot(hour));
			JoinRequest pending = testAds.addRequest(row, JoinRequestStatus.PENDING);
			Long bookingId = row.getAd().getBooking().getId();
			// İptalde iadesi yapılacak ödeme
			jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) "
					+ "VALUES (?, gen_random_uuid(), 1500, 'SUCCEEDED')", bookingId);

			Future<Integer> suspension = executor.submit(() -> suspend(player));
			Future<Integer> cancellation = executor.submit(() -> send(ownerLogin,
					"/api/bookings/" + bookingId + "/staff-cancel", "{\"reason\": \"Zemin bakımı\"}"));

			assertThat(statusOf(suspension)).isEqualTo(200);
			assertThat(statusOf(cancellation)).isEqualTo(200);
			assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class,
					pending.getPlayer().getId())).isEqualTo(1);
		}
	}

	@Test
	@DisplayName("Aynı anda gelen askı ve davet kabulünden sonra hesap askıda ve oturumsuzdur (FR-61, FR-67)")
	void suspendsWhileAcceptingInvitation() throws Exception {
		for (int i = 0; i < 8; i++) {
			User player = testUsers.create(UserRole.PLAYER);
			testInvitations.invite(business, player.getEmail(), "012345");
			String login = testUsers.login(player);

			Future<Integer> suspension = executor.submit(() -> suspend(player));
			Future<Integer> acceptance = executor.submit(
					() -> send(login, "/api/invitations/accept-as-player", "{\"code\": \"012345\"}"));

			assertThat(statusOf(suspension)).isEqualTo(200);
			assertThat(statusOf(acceptance)).isIn(204, 401, 422);
			assertThat(jdbc.queryForObject("SELECT suspended_at IS NOT NULL FROM users WHERE id = ?", Boolean.class,
					player.getId())).isTrue();
			assertThat(countSessions(player)).isZero();
		}
	}

	// Yardımcılar

	private Instant slot(int hour) {
		return TurkeyTime.at(tuesday, hour);
	}

	/** Oyuncunun yeni rezervasyonuna, üç forvet arayan açık ilan kaydeder; ilanın satırını döndürür. */
	private AdPosition addAd(User owner, Instant startsAt) {
		Booking booking = testBusinesses.addBooking(pitch, startsAt);
		jdbc.update("UPDATE bookings SET player_id = ? WHERE id = ?", owner.getId(), booking.getId());
		return testAds.addPosition(testAds.add(booking), PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 3);
	}

	/** İstekler HTTP durumunu döndürür. */
	private int suspend(User user) throws Exception {
		return send(adminLogin, "/api/admin/users/" + user.getId() + "/suspend", "");
	}

	private int send(String login, String address, String body) throws Exception {
		return mvc.perform(post(address).header("Authorization", login).contentType(MediaType.APPLICATION_JSON)
				.content(body)).andReturn().getResponse().getStatus();
	}

	private int login(User user) throws Exception {
		return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(user.getEmail(), PASSWORD)))
				.andReturn().getResponse().getStatus();
	}

	private int statusOf(Future<Integer> response) throws Exception {
		return response.get(30, TimeUnit.SECONDS);
	}

	private int countOpenAds() {
		return jdbc.queryForObject("SELECT count(*) FROM player_ads WHERE status <> 'CLOSED'", Integer.class);
	}

	private int countSessions(User user) {
		return jdbc.queryForObject("SELECT count(*) FROM sessions WHERE user_id = ?", Integer.class, user.getId());
	}

}
