package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.JoinRequest;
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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ParticipationTest {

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
	private JdbcTemplate jdbc;

	private Pitch pitch;

	private User adOwner;

	/** Pazartesi 20:00'deki maçın, bir forvet ve bir kaleci arayan ilanı. */
	private PlayerAd ad;

	private AdPosition forward;

	private AdPosition goalkeeper;

	private LocalDate monday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveAd() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12));
		pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(monday, 20));
		adOwner = booking.getPlayer();
		ad = testAds.add(booking);
		forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		goalkeeper = testAds.addPosition(ad, PlayerPosition.GOALKEEPER, PlayerLevel.BEGINNER, 1);
	}

	// Dolma ve yeniden açılma

	@Test
	@DisplayName("Bütün yerler dolunca ilan dolar ve aramadan çıkar, bekleyen istek kalır (FR-55)")
	void fillsAd() throws Exception {
		JoinRequest forwardRequest = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		JoinRequest goalkeeperRequest = testAds.addRequest(goalkeeper, JoinRequestStatus.PENDING);
		JoinRequest waiting = testAds.addRequest(forward, JoinRequestStatus.PENDING);

		change(adOwner, forwardRequest, "accept").andExpect(jsonPath("$.status").value("OPEN"));
		assertFoundInSearch(1);
		change(adOwner, goalkeeperRequest, "accept").andExpect(jsonPath("$.status").value("FULL"))
				.andExpect(jsonPath("$.requests", hasSize(1)))
				.andExpect(jsonPath("$.requests[0].id").value(waiting.getId()));

		assertFoundInSearch(0);
		assertThat(statusOf(waiting)).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("Dolu satıra istek gönderilemez ve o satırın isteği kabul edilemez (FR-51, FR-52)")
	void rejectsFullPosition() throws Exception {
		testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		JoinRequest waiting = testAds.addRequest(forward, JoinRequestStatus.PENDING);

		send(testUsers.create(UserRole.PLAYER), forward).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("POSITION_FULL"))
				.andExpect(jsonPath("$.detail").value("Bu yer az önce doldu. Başka bir satır seç."));
		change(adOwner, waiting, "accept").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("POSITION_FULL"));

		assertThat(statusOf(waiting)).isEqualTo("PENDING");
		assertThat(countNotifications()).isZero();
		// İlanın diğer satırında yer vardır
		send(testUsers.create(UserRole.PLAYER), goalkeeper).andExpect(status().isCreated());
	}

	@ParameterizedTest
	@ValueSource(strings = {"leave", "remove"})
	@DisplayName("Oyuncu ayrılınca dolmuş ilan yeniden açılır ve bekleyen istek kabul edilir (FR-54, FR-72)")
	void reopensAd(String action) throws Exception {
		JoinRequest accepted = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		testAds.addRequest(goalkeeper, JoinRequestStatus.ACCEPTED);
		JoinRequest waiting = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		jdbc.update("UPDATE player_ads SET status = 'FULL'");
		User actor = action.equals("leave") ? accepted.getPlayer() : adOwner;

		change(actor, accepted, action).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.positions[0].openCount").value(1));
		assertFoundInSearch(1);

		change(adOwner, waiting, "accept").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FULL"));
	}

	@Test
	@DisplayName("Vazgeçen oyuncuyu ilan sahibi, çıkarılanı oyuncu bildirimle öğrenir (FR-58)")
	void notifiesOtherSide() throws Exception {
		JoinRequest leaving = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		JoinRequest removed = testAds.addRequest(goalkeeper, JoinRequestStatus.ACCEPTED);

		change(leaving.getPlayer(), leaving, "leave").andExpect(status().isOk());
		change(adOwner, removed, "remove").andExpect(status().isOk());

		assertThat(notificationsOf(adOwner)).containsExactly("PARTICIPANT_LEFT");
		assertThat(notificationsOf(leaving.getPlayer())).isEmpty();
		assertThat(notificationsOf(removed.getPlayer())).containsExactly("PARTICIPANT_REMOVED");
	}

	@Test
	@DisplayName("Son yere aynı anda gelen iki kabulden yalnız biri işlenir (FR-52)")
	void acceptsOneForLastPlace() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			// Hangisinin önce işleneceği belli değildir; 8 ayrı ilanda denenir
			for (int hour = 0; hour < 8; hour++) {
				Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(monday.plusDays(1), hour));
				PlayerAd triedAd = testAds.add(booking);
				AdPosition row = testAds.addPosition(triedAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
				JoinRequest first = testAds.addRequest(row, JoinRequestStatus.PENDING);
				JoinRequest second = testAds.addRequest(row, JoinRequestStatus.PENDING);

				Future<String> firstResult = executor
						.submit(() -> resultOf(change(booking.getPlayer(), first, "accept")));
				Future<String> secondResult = executor
						.submit(() -> resultOf(change(booking.getPlayer(), second, "accept")));

				assertThat(List.of(firstResult.get(30, TimeUnit.SECONDS), secondResult.get(30, TimeUnit.SECONDS)))
						.containsExactlyInAnyOrder("200", "409 POSITION_FULL");
				assertThat(List.of(statusOf(first), statusOf(second))).containsExactlyInAnyOrder("ACCEPTED", "PENDING");
			}
		}
	}

	// Son 1 saat

	@Test
	@DisplayName("Maça 61 dakika varken oyuncu vazgeçer, ilan sahibi oyuncu çıkarır (FR-54, FR-72)")
	void allowsChangeBeforeLastHour() throws Exception {
		JoinRequest leaving = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		JoinRequest removed = testAds.addRequest(goalkeeper, JoinRequestStatus.ACCEPTED);
		clock.set(minutesBeforeMatch(61));

		change(leaving.getPlayer(), leaving, "leave").andExpect(status().isOk());
		change(adOwner, removed, "remove").andExpect(status().isOk());

		assertThat(statusOf(leaving)).isEqualTo("LEFT");
		assertThat(statusOf(removed)).isEqualTo("REMOVED");
	}

	@Test
	@DisplayName("Maça 59 dakika varken vazgeçilemez ve oyuncu çıkarılamaz (FR-54, FR-72)")
	void rejectsChangeInLastHour() throws Exception {
		JoinRequest accepted = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		clock.set(minutesBeforeMatch(59));

		change(accepted.getPlayer(), accepted, "leave").andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("LAST_HOUR"))
				.andExpect(jsonPath("$.detail").value("Maça 1 saatten az kaldığı için katılım değiştirilemez."));
		change(adOwner, accepted, "remove").andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("LAST_HOUR"));

		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Maça 59 dakika varken istek gönderilir, geri çekilir, kabul ve reddedilir (FR-55)")
	void allowsRequestsInLastHour() throws Exception {
		JoinRequest withdrawn = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		JoinRequest rejected = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		JoinRequest accepted = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		clock.set(minutesBeforeMatch(59));

		send(testUsers.create(UserRole.PLAYER), forward).andExpect(status().isCreated());
		change(withdrawn.getPlayer(), withdrawn, "withdraw").andExpect(status().isOk());
		change(adOwner, rejected, "reject").andExpect(status().isOk());
		change(adOwner, accepted, "accept").andExpect(status().isOk());
	}

	@Test
	@DisplayName("Ayrıntı son saati, maçın başladığını ve bittiğini bildirir (FR-54)")
	void showsMatchTime() throws Exception {
		User player = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED).getPlayer();

		clock.set(minutesBeforeMatch(61));
		assertTimes(player, false, false, false);
		clock.set(minutesBeforeMatch(59));
		assertTimes(player, true, false, false);
		clock.set(TurkeyTime.at(monday, 20));
		assertTimes(player, true, true, false);
		clock.set(TurkeyTime.at(monday, 21));
		assertTimes(player, true, true, true);
	}

	// Son 30 dakika

	@Test
	@DisplayName("Maça 29 dakika varken bekleyen istek düşmüş görünür; kaydı değişmez, bildirim gitmez (FR-55)")
	void dropsPendingRequest() throws Exception {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		clock.set(minutesBeforeMatch(29));

		detail(request.getPlayer()).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.myRequest.status").value("DROPPED"));
		detail(adOwner).andExpect(jsonPath("$.requests", hasSize(0)))
				.andExpect(jsonPath("$.totalRequestCount").value(1));

		assertThat(statusOf(request)).isEqualTo("PENDING");
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Maça 29 dakika varken istek gönderilemez, geri çekilemez, kabul ve reddedilemez (FR-55)")
	void rejectsRequestsInLastHalfHour() throws Exception {
		JoinRequest request = testAds.addRequest(forward, JoinRequestStatus.PENDING);
		clock.set(minutesBeforeMatch(29));

		send(testUsers.create(UserRole.PLAYER), forward).andExpect(status().isNotFound());
		assertThat(resultOf(change(request.getPlayer(), request, "withdraw"))).isEqualTo("409 JOIN_REQUEST_CHANGED");
		assertThat(resultOf(change(adOwner, request, "accept"))).isEqualTo("409 JOIN_REQUEST_CHANGED");
		assertThat(resultOf(change(adOwner, request, "reject"))).isEqualTo("409 JOIN_REQUEST_CHANGED");

		assertThat(statusOf(request)).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("Kabul edilmiş oyuncu maça 29 dakika varken de ilanı ve telefonu görür (FR-53)")
	void keepsParticipantInLastHalfHour() throws Exception {
		User player = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED).getPlayer();
		clock.set(minutesBeforeMatch(29));

		detail(player).andExpect(status().isOk())
				.andExpect(jsonPath("$.myRequest.status").value("ACCEPTED"))
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(adOwner.getPhone()));
		detail(adOwner).andExpect(jsonPath("$.participants[0].phone").value(player.getPhone()));
	}

	// Yardımcılar

	private ResultActions send(User user, AdPosition row) throws Exception {
		return mvc.perform(post("/api/ads/" + ad.getId() + "/requests").header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content("{\"positionId\": " + row.getId() + "}"));
	}

	private ResultActions change(User user, JoinRequest request, String action) throws Exception {
		return mvc.perform(post("/api/join-requests/" + request.getId() + "/" + action)
				.header("Authorization", testUsers.login(user)));
	}

	private ResultActions detail(User user) throws Exception {
		return mvc.perform(get("/api/ads/" + ad.getId()).header("Authorization", testUsers.login(user)));
	}

	/** Başka bir oyuncunun aramasında kaç ilan çıktığı denetlenir. */
	private void assertFoundInSearch(int count) throws Exception {
		mvc.perform(get("/api/ads").header("Authorization", testUsers.login(testUsers.create(UserRole.PLAYER))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(count));
	}

	private void assertTimes(User player, boolean lastHour, boolean started, boolean ended) throws Exception {
		detail(player).andExpect(status().isOk())
				.andExpect(jsonPath("$.lastHour").value(lastHour))
				.andExpect(jsonPath("$.started").value(started))
				.andExpect(jsonPath("$.ended").value(ended));
	}

	private String statusOf(JoinRequest request) {
		return jdbc.queryForObject("SELECT status FROM join_requests WHERE id = ?", String.class, request.getId());
	}

	private int countNotifications() {
		return jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
	}

	private List<String> notificationsOf(User user) {
		return jdbc.queryForList("SELECT type FROM notifications WHERE user_id = ? ORDER BY id", String.class,
				user.getId());
	}

	/** "200" veya hata kodu varsa "409 POSITION_FULL" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

	private Instant minutesBeforeMatch(int minutes) {
		return TurkeyTime.at(monday, 20).minusSeconds(minutes * 60L);
	}

}
