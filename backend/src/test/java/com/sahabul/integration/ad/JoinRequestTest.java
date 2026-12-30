package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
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
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.service.event.NotificationTexts;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class JoinRequestTest {

	private static final List<String> ACTIONS = List.of("withdraw", "leave", "accept", "reject", "remove");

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

	/** İlan sahibinin pazartesi 20:00'deki rezervasyonu. */
	private Booking booking;

	private User adOwner;

	private PlayerAd ad;

	/** İlanda aranan 2 forvet. */
	private AdPosition forward;

	/** İlana istek gönderen oyuncu. */
	private User player;

	private LocalDate monday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveAd() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		booking = testBusinesses.addBooking(pitch, TurkeyTime.at(monday, 20));
		adOwner = booking.getPlayer();
		ad = testAds.add(booking);
		forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 2);
		player = testUsers.create(UserRole.PLAYER);
	}

	// Gönderme

	@Test
	@DisplayName("Oyuncu istek gönderir; kendi isteğini görür, ilan sahibine bildirim gider (FR-51, FR-58)")
	void sendsRequest() throws Exception {
		send(player).andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(ad.getId()))
				.andExpect(jsonPath("$.own").value(false))
				.andExpect(jsonPath("$.myRequest.positionId").value(forward.getId()))
				.andExpect(jsonPath("$.myRequest.status").value("PENDING"))
				.andExpect(jsonPath("$.myRequest.createdAt").isNotEmpty())
				.andExpect(jsonPath("$.myRequest.matchCancelled").value(false))
				.andExpect(jsonPath("$.myRequest.ownerPhone").isEmpty())
				.andExpect(jsonPath("$.requests").isEmpty())
				.andExpect(jsonPath("$.participants").isEmpty())
				.andExpect(jsonPath("$.totalRequestCount").isEmpty());

		assertThat(notificationsOf(adOwner)).containsExactly("JOIN_REQUEST_RECEIVED");
		assertThat(notificationsOf(player)).isEmpty();
	}

	@Test
	@DisplayName("İstek bildirimi ilanı açar; açıklamasında işletme, saha ve maçın saati yazar (FR-58)")
	void notificationShowsMatch() throws Exception {
		send(player).andExpect(status().isCreated());

		Map<String, Object> notification = jdbc.queryForMap("SELECT target_type, target_id, body FROM notifications");
		assertThat(notification).containsEntry("target_type", "AD")
				.containsEntry("target_id", ad.getId())
				.containsEntry("body", NotificationTexts.match("Örnek Halı Saha · A Sahası", booking.getStartsAt()));
	}

	@Test
	@DisplayName("İlan sahibi bekleyen istekleri geliş sırasıyla görür (FR-52)")
	void listsRequestsInOrder() throws Exception {
		User secondPlayer = testUsers.create(UserRole.PLAYER);
		send(player).andExpect(status().isCreated());
		send(secondPlayer).andExpect(status().isCreated());

		detail(adOwner).andExpect(status().isOk())
				.andExpect(jsonPath("$.own").value(true))
				.andExpect(jsonPath("$.myRequest").isEmpty())
				.andExpect(jsonPath("$.requests[*].playerName",
						contains(player.getFullName(), secondPlayer.getFullName())))
				.andExpect(jsonPath("$.requests[0].positionId").value(forward.getId()))
				.andExpect(jsonPath("$.participants", hasSize(0)))
				.andExpect(jsonPath("$.totalRequestCount").value(2));
	}

	@Test
	@DisplayName("Satır seçilmeden istek gönderilemez (FR-51)")
	void needsPosition() throws Exception {
		mvc.perform(post("/api/ads/" + ad.getId() + "/requests").header("Authorization", testUsers.login(player))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("positionId"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Bir satır seç."));
	}

	@Test
	@DisplayName("Oyuncu kendi ilanına istek gönderemez (FR-51)")
	void rejectsOwnAd() throws Exception {
		send(adOwner).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		assertThat(countRequests()).isZero();
	}

	@Test
	@DisplayName("Olmayan ilan, olmayan satır ve başka ilanın satırı 404 alır (FR-51)")
	void rejectsUnknownAdAndPosition() throws Exception {
		PlayerAd otherAd = testAds.add(testBusinesses.addBooking(pitch, TurkeyTime.at(monday, 21)));
		AdPosition otherRow = testAds.addPosition(otherAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);

		send(player, 0L, forward.getId()).andExpect(status().isNotFound());
		send(player, ad.getId(), 0L).andExpect(status().isNotFound());
		send(player, ad.getId(), otherRow.getId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));

		assertThat(countRequests()).isZero();
	}

	@ParameterizedTest
	@EnumSource(JoinRequestStatus.class)
	@DisplayName("Aynı ilana ikinci istek, ilki ne durumda olursa olsun gönderilemez (FR-51)")
	void rejectsSecondRequest(JoinRequestStatus status) throws Exception {
		testAds.addRequest(forward, player, status);

		send(player).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ALREADY_REQUESTED"))
				.andExpect(jsonPath("$.detail").value("Bu ilana daha önce istek gönderdin."));

		assertThat(countRequests()).isEqualTo(1);
	}

	@Test
	@DisplayName("Aynı rezervasyonun kapanan ilanındaki istek, yeni ilana istek göndermeyi engellemez (FR-51)")
	void allowsRequestToNewAd() throws Exception {
		testAds.addRequest(forward, player, JoinRequestStatus.DROPPED);
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");
		PlayerAd newAd = testAds.add(booking);
		AdPosition newRow = testAds.addPosition(newAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);

		send(player, newAd.getId(), newRow.getId()).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Aynı anda gelen 8 aynı istekten yalnız biri kaydedilir ve tek bildirim gider (FR-51)")
	void savesOneOfSimultaneousRequests() throws Exception {
		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> resultOf(send(player))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("201");
		assertThat(results).filteredOn("409 ALREADY_REQUESTED"::equals).hasSize(7);
		assertThat(countRequests()).isEqualTo(1);
		assertThat(notificationsOf(adOwner)).containsExactly("JOIN_REQUEST_RECEIVED");
	}

	@Test
	@DisplayName("Oyuncu çalışan yapılırken gelen istek bekler, sonra 401 alır (FR-10)")
	void rejectsPlayerWhoBecameEmployee() throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update("UPDATE users SET role = 'EMPLOYEE' WHERE id = ?", player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> send(player));
				// Oyuncunun satırı kilitli olduğu sürece istek sonuçlanmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		}
		assertThat(countRequests()).isZero();
	}

	// Kabul, ret ve geri çekme

	@Test
	@DisplayName("İlan sahibi isteği kabul eder; yer azalır, oyuncu katılanlara geçer ve bildirim alır (FR-52, FR-58)")
	void acceptsRequest() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		change(adOwner, request, "accept").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.positions[0].openCount").value(1))
				.andExpect(jsonPath("$.requests", hasSize(0)))
				.andExpect(jsonPath("$.participants[0].id").value(request.getId()))
				.andExpect(jsonPath("$.participants[0].positionId").value(forward.getId()))
				.andExpect(jsonPath("$.participants[0].playerName").value(player.getFullName()))
				.andExpect(jsonPath("$.totalRequestCount").value(1));

		detail(player).andExpect(jsonPath("$.myRequest.status").value("ACCEPTED"));
		assertThat(notificationsOf(player)).containsExactly("JOIN_REQUEST_ACCEPTED");
		assertThat(notificationsOf(adOwner)).isEmpty();
	}

	@Test
	@DisplayName("İlan sahibi isteği reddeder; yer azalmaz, oyuncu bildirim alır (FR-52, FR-58)")
	void rejectsRequest() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		change(adOwner, request, "reject").andExpect(status().isOk())
				.andExpect(jsonPath("$.positions[0].openCount").value(2))
				.andExpect(jsonPath("$.requests", hasSize(0)))
				.andExpect(jsonPath("$.participants", hasSize(0)))
				.andExpect(jsonPath("$.totalRequestCount").value(1));

		detail(player).andExpect(jsonPath("$.myRequest.status").value("REJECTED"));
		assertThat(notificationsOf(player)).containsExactly("JOIN_REQUEST_REJECTED");
		assertThat(notificationsOf(adOwner)).isEmpty();
	}

	@Test
	@DisplayName("Oyuncu isteğini geri çeker; kimseye bildirim gitmez (FR-51)")
	void withdrawsRequest() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		change(player, request, "withdraw").andExpect(status().isOk())
				.andExpect(jsonPath("$.myRequest.status").value("WITHDRAWN"));

		detail(adOwner).andExpect(jsonPath("$.requests", hasSize(0)));
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Durum değişince değişme zamanı da yazılır")
	void savesTimeOfChange() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		change(adOwner, request, "accept").andExpect(status().isOk());

		Instant changedAt = jdbc.queryForObject("SELECT status_changed_at FROM join_requests", Timestamp.class)
				.toInstant();
		// Testin saati pazartesi öğlendir; kayıt gerçek saatle açılmıştır
		assertThat(changedAt).isBetween(TurkeyTime.at(monday, 12), TurkeyTime.at(monday, 13));
	}

	// Telefon

	@Test
	@DisplayName("İstek beklerken iki taraf da diğerinin telefonunu görmez (FR-53)")
	void hidesPhonesOfPendingRequest() throws Exception {
		testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		assertPhonesHidden();
	}

	@Test
	@DisplayName("Kabulden sonra iki taraf birbirinin telefonunu görür, başka oyuncu ikisini de görmez (FR-53)")
	void showsPhonesAfterAcceptance() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		change(adOwner, request, "accept")
				.andExpect(jsonPath("$.participants[0].phone").value(player.getPhone()));

		detail(player).andExpect(jsonPath("$.myRequest.ownerPhone").value(adOwner.getPhone()));
		String otherPlayerView = bodyOf(detail(testUsers.create(UserRole.PLAYER)));
		assertThat(otherPlayerView).doesNotContain(player.getPhone(), adOwner.getPhone(), player.getFullName());
	}

	@ParameterizedTest
	@ValueSource(strings = {"leave", "remove"})
	@DisplayName("Oyuncu vazgeçince veya çıkarılınca iki taraf da telefonu artık görmez (FR-53)")
	void hidesPhonesAfterParticipationEnds(String action) throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.ACCEPTED);
		User actor = action.equals("leave") ? player : adOwner;

		change(actor, request, action).andExpect(status().isOk());

		assertPhonesHidden();
	}

	// Yetki

	@Test
	@DisplayName("Başka oyuncu isteği değiştiremez, 404 alır (FR-10)")
	void rejectsOtherPlayers() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);
		User otherPlayer = testUsers.create(UserRole.PLAYER);

		for (String action : ACTIONS) {
			change(otherPlayer, request, action).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			mvc.perform(post("/api/join-requests/0/" + action).header("Authorization", testUsers.login(player)))
					.andExpect(status().isNotFound());
		}

		assertThat(statusOf(request)).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("İlan sahibi isteği geri çekemez; gönderen kendi isteğini kabul edemez (FR-10)")
	void rejectsWrongSide() throws Exception {
		JoinRequest pending = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);
		JoinRequest accepted = testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);

		change(adOwner, pending, "withdraw").andExpect(status().isNotFound());
		change(adOwner, accepted, "leave").andExpect(status().isNotFound());
		change(player, pending, "accept").andExpect(status().isNotFound());
		change(player, pending, "reject").andExpect(status().isNotFound());
		change(accepted.getPlayer(), accepted, "remove").andExpect(status().isNotFound());

		assertThat(statusOf(pending)).isEqualTo("PENDING");
		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
	}

	@Test
	@DisplayName("Adresleri yalnız oyuncu kullanır; diğer roller 403, girişsiz istek 401 alır (FR-10)")
	void allowsOnlyPlayers() throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);
		List<User> staff = List.of(business.getOwner(), testBusinesses.hire(business), testUsers.create(UserRole.ADMIN));

		for (User user : staff) {
			send(user).andExpect(status().isForbidden());
			mvc.perform(get("/api/join-requests").header("Authorization", testUsers.login(user)))
					.andExpect(status().isForbidden());
			for (String action : ACTIONS) {
				change(user, request, action).andExpect(status().isForbidden());
			}
		}

		mvc.perform(post("/api/ads/" + ad.getId() + "/requests").contentType(MediaType.APPLICATION_JSON)
				.content("{\"positionId\": 1}")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/join-requests")).andExpect(status().isUnauthorized());
		for (String action : ACTIONS) {
			mvc.perform(post("/api/join-requests/" + request.getId() + "/" + action))
					.andExpect(status().isUnauthorized());
		}
	}

	// Durum geçişleri

	@ParameterizedTest
	@CsvSource({
			"withdraw, PENDING, WITHDRAWN, 0",
			"leave, ACCEPTED, LEFT, 1",
			"accept, PENDING, ACCEPTED, 1",
			"reject, PENDING, REJECTED, 1",
			"remove, ACCEPTED, REMOVED, 1"})
	@DisplayName("İşlem iki kez gönderilince ikisi de 200 alır, bildirim bir kez gider (FR-58)")
	void repeatsSafely(String action, JoinRequestStatus from, String to, int notificationCount) throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, from);
		User actor = actorOf(action);

		change(actor, request, action).andExpect(status().isOk());
		change(actor, request, action).andExpect(status().isOk());

		assertThat(statusOf(request)).isEqualTo(to);
		assertThat(countNotifications()).isEqualTo(notificationCount);
	}

	@ParameterizedTest
	@CsvSource({
			"withdraw, PENDING, WITHDRAWN",
			"leave, ACCEPTED, LEFT",
			"accept, PENDING, ACCEPTED",
			"reject, PENDING, REJECTED",
			"remove, ACCEPTED, REMOVED"})
	@DisplayName("Uygun durumda olmayan istek değişmez, 409 alır (FR-51, FR-52)")
	void rejectsOtherTransitions(String action, JoinRequestStatus from, JoinRequestStatus to) throws Exception {
		JoinRequest request = testAds.addRequest(forward, player, JoinRequestStatus.PENDING);

		for (JoinRequestStatus status : JoinRequestStatus.values()) {
			if (status == from || status == to) {
				continue;
			}
			jdbc.update("UPDATE join_requests SET status = ?", status.name());

			change(actorOf(action), request, action).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("JOIN_REQUEST_CHANGED"));

			assertThat(statusOf(request)).isEqualTo(status.name());
		}
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Aynı anda gelen kabul ve geri çekmeden yalnız biri işlenir (FR-52)")
	void processesOneOfAcceptAndWithdraw() throws Exception {
		AdPosition wideRow = testAds.addPosition(ad, PlayerPosition.ANY, PlayerLevel.BEGINNER, 10);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			// Hangisinin önce işleneceği belli değildir; 8 ayrı istekte denenir
			for (int i = 0; i < 8; i++) {
				JoinRequest request = testAds.addRequest(wideRow, JoinRequestStatus.PENDING);

				Future<String> accept = executor.submit(() -> resultOf(change(adOwner, request, "accept")));
				Future<String> withdraw = executor
						.submit(() -> resultOf(change(request.getPlayer(), request, "withdraw")));

				String acceptResult = accept.get(30, TimeUnit.SECONDS);
				String withdrawResult = withdraw.get(30, TimeUnit.SECONDS);
				assertThat(List.of(acceptResult, withdrawResult))
						.containsExactlyInAnyOrder("200", "409 JOIN_REQUEST_CHANGED");
				assertThat(statusOf(request)).isEqualTo(acceptResult.equals("200") ? "ACCEPTED" : "WITHDRAWN");
			}
		}
	}

	// Yardımcılar

	private ResultActions send(User user) throws Exception {
		return send(user, ad.getId(), forward.getId());
	}

	private ResultActions send(User user, Long adId, Long positionId) throws Exception {
		return mvc.perform(post("/api/ads/" + adId + "/requests").header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content("{\"positionId\": " + positionId + "}"));
	}

	private ResultActions change(User user, JoinRequest request, String action) throws Exception {
		return mvc.perform(post("/api/join-requests/" + request.getId() + "/" + action)
				.header("Authorization", testUsers.login(user)));
	}

	private ResultActions detail(User user) throws Exception {
		return mvc.perform(get("/api/ads/" + ad.getId()).header("Authorization", testUsers.login(user)));
	}

	/** İşlemi yapabilecek kişi: isteği gönderen veya ilan sahibi. */
	private User actorOf(String action) {
		return action.equals("withdraw") || action.equals("leave") ? player : adOwner;
	}

	/** Oyuncu ile ilan sahibi hiçbir cevapta birbirinin telefonunu ve e-postasını görmez. */
	private void assertPhonesHidden() throws Exception {
		String playerRequests = bodyOf(
				mvc.perform(get("/api/join-requests").header("Authorization", testUsers.login(player))));

		assertThat(bodyOf(detail(player))).doesNotContain(adOwner.getPhone(), adOwner.getEmail());
		assertThat(playerRequests).doesNotContain(adOwner.getPhone(), adOwner.getEmail());
		assertThat(bodyOf(detail(adOwner))).doesNotContain(player.getPhone(), player.getEmail());
	}

	private String bodyOf(ResultActions response) throws Exception {
		return response.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private String statusOf(JoinRequest request) {
		return jdbc.queryForObject("SELECT status FROM join_requests WHERE id = ?", String.class, request.getId());
	}

	private int countRequests() {
		return jdbc.queryForObject("SELECT count(*) FROM join_requests", Integer.class);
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

}
