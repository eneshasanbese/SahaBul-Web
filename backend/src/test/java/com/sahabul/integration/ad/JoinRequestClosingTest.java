package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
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
import org.junit.jupiter.params.ParameterizedTest;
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
class JoinRequestClosingTest {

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

	/** İlan sahibinin salı 20:00'deki rezervasyonu. */
	private Booking booking;

	private User adOwner;

	private PlayerAd ad;

	private AdPosition row;

	private JoinRequest pending;

	private JoinRequest accepted;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar; ilanda bir bekleyen, bir kabul edilmiş istek vardır. */
	@BeforeEach
	void saveAdWithRequests() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		booking = addPaidBooking(20);
		adOwner = booking.getPlayer();
		ad = testAds.add(booking);
		row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 3);
		pending = testAds.addRequest(row, JoinRequestStatus.PENDING);
		accepted = testAds.addRequest(row, JoinRequestStatus.ACCEPTED);
	}

	// Sahibinin kapatması

	@Test
	@DisplayName("Sahibi ilanı kapatınca bekleyen istek düşer; gönderen bildirim alır ve ilanı görmeyi sürdürür (FR-55, FR-58)")
	void ownerClosingDropsPending() throws Exception {
		close(ad).andExpect(status().isOk());

		assertThat(statusOf(pending)).isEqualTo("DROPPED");
		assertThat(titlesOf(pending.getPlayer())).containsExactly("İlan kapandı");
		detail(pending.getPlayer()).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.myRequest.status").value("DROPPED"));
	}

	@Test
	@DisplayName("Sahibi ilanı kapatınca kabul edilmiş katılım ve telefon paylaşımı sürer, bildirim gitmez (FR-53, FR-55)")
	void ownerClosingKeepsParticipant() throws Exception {
		close(ad).andExpect(status().isOk())
				.andExpect(jsonPath("$.participants[0].phone").value(accepted.getPlayer().getPhone()));

		detail(accepted.getPlayer()).andExpect(status().isOk())
				.andExpect(jsonPath("$.myRequest.status").value("ACCEPTED"))
				.andExpect(jsonPath("$.myRequest.matchCancelled").value(false))
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(adOwner.getPhone()));
		assertThat(titlesOf(accepted.getPlayer())).isEmpty();
	}

	@Test
	@DisplayName("Kapanmış ilandan oyuncu vazgeçer, ilan kapalı kalır (FR-54)")
	void playerLeavesClosedAd() throws Exception {
		close(ad).andExpect(status().isOk());

		change(accepted.getPlayer(), accepted, "leave").andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"));

		assertThat(statusOf(accepted)).isEqualTo("LEFT");
	}

	@Test
	@DisplayName("Kapanmış ilandan oyuncu çıkarılamaz (FR-72)")
	void rejectsRemovalFromClosedAd() throws Exception {
		close(ad).andExpect(status().isOk());

		change(adOwner, accepted, "remove").andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("AD_CLOSED"))
				.andExpect(jsonPath("$.detail").value("İlan kapandığı için oyuncu çıkarılamaz."));

		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
	}

	@ParameterizedTest
	@EnumSource(JoinRequestStatus.class)
	@DisplayName("Kapanmış ilanı isteği olan oyuncu görür, kapanma nedenini görmez (FR-55)")
	void showsClosedAdToSender(JoinRequestStatus status) throws Exception {
		User sender = testAds.addRequest(row, status).getPlayer();
		close(ad).andExpect(status().isOk()).andExpect(jsonPath("$.closeReason").value("OWNER"));

		detail(sender).andExpect(status().isOk()).andExpect(jsonPath("$.closeReason").isEmpty());
		detail(testUsers.create(UserRole.PLAYER)).andExpect(status().isNotFound());
	}

	// Rezervasyonun iptali

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	@DisplayName("Oyuncunun ve işletmenin iptalini bekleyen ve kabul edilmiş oyuncular öğrenir (FR-58)")
	void tellsCancellation(boolean cancelledByPlayer) throws Exception {
		if (cancelledByPlayer) {
			cancel(booking).andExpect(status().isOk());
		} else {
			cancelByBusiness().andExpect(status().isOk());
		}

		assertThat(statusOf(pending)).isEqualTo("DROPPED");
		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
		assertThat(titlesOf(pending.getPlayer())).containsExactly("Maç iptal edildi");
		assertThat(titlesOf(accepted.getPlayer())).containsExactly("Maç iptal edildi");
	}

	@ParameterizedTest
	@EnumSource(value = JoinRequestStatus.class, names = {"REJECTED", "WITHDRAWN", "LEFT", "REMOVED", "DROPPED"})
	@DisplayName("İsteği sonuçlanmış oyuncu ve ilan sahibi, ilanın iptali bildirimini almaz (FR-58)")
	void doesNotTellOthers(JoinRequestStatus status) throws Exception {
		User other = testAds.addRequest(row, status).getPlayer();

		cancel(booking).andExpect(status().isOk());

		assertThat(titlesOf(other)).isEmpty();
		assertThat(titlesOf(adOwner)).doesNotContain("Maç iptal edildi", "İlan kapandı");
	}

	@Test
	@DisplayName("Maçı iptal edilen oyuncu bunu ilanda görür ve artık vazgeçemez (FR-54)")
	void showsCancelledMatch() throws Exception {
		cancel(booking).andExpect(status().isOk());

		detail(accepted.getPlayer()).andExpect(status().isOk())
				.andExpect(jsonPath("$.myRequest.status").value("ACCEPTED"))
				.andExpect(jsonPath("$.myRequest.matchCancelled").value(true));
		change(accepted.getPlayer(), accepted, "leave").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"));
		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
	}

	@Test
	@DisplayName("Önceden kapatılmış ilanın kabul edilmiş oyuncusu iptali öğrenir, düşen oyuncusu öğrenmez (FR-58)")
	void tellsCancellationOfClosedAd() throws Exception {
		close(ad).andExpect(status().isOk());

		cancel(booking).andExpect(status().isOk());

		assertThat(titlesOf(accepted.getPlayer())).containsExactly("Maç iptal edildi");
		assertThat(titlesOf(pending.getPlayer())).containsExactly("İlan kapandı");
		assertThat(jdbc.queryForObject("SELECT close_reason FROM player_ads", String.class)).isEqualTo("OWNER");
	}

	@Test
	@DisplayName("Rezervasyonun eski ve yeni ilanındaki oyuncuların hepsi iptali öğrenir (FR-58)")
	void tellsPlayersOfAllAds() throws Exception {
		close(ad).andExpect(status().isOk());
		PlayerAd newAd = testAds.add(booking);
		AdPosition newRow = testAds.addPosition(newAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		User newPlayer = testAds.addRequest(newRow, JoinRequestStatus.PENDING).getPlayer();

		cancel(booking).andExpect(status().isOk());

		assertThat(titlesOf(accepted.getPlayer())).containsExactly("Maç iptal edildi");
		assertThat(titlesOf(newPlayer)).containsExactly("Maç iptal edildi");
	}

	@Test
	@DisplayName("Maça 20 dakika kala iptali yalnız kabul edilmiş oyuncu öğrenir (FR-58)")
	void tellsOnlyParticipantInLastHalfHour() throws Exception {
		clock.set(TurkeyTime.at(tuesday, 20).minusSeconds(20 * 60));

		cancelByBusiness().andExpect(status().isOk());

		assertThat(titlesOf(accepted.getPlayer())).containsExactly("Maç iptal edildi");
		assertThat(titlesOf(pending.getPlayer())).isEmpty();
	}

	// Aynı anda gelen işlemler

	@Test
	@DisplayName("İlan kapatılırken gelen kabul ve yeni istek bekler, sonra 409 ve 404 alır (FR-55)")
	void waitsForClosing() throws Exception {
		User newPlayer = testUsers.create(UserRole.PLAYER);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			List<Future<ResultActions>> responses = transactions.execute(transaction -> {
				jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");
				jdbc.update("UPDATE join_requests SET status = 'DROPPED' WHERE id = ?", pending.getId());
				Future<ResultActions> accept = executor.submit(() -> change(adOwner, pending, "accept"));
				Future<ResultActions> send = executor.submit(() -> send(newPlayer, ad, row));
				// İlanın satırı kilitli olduğu sürece ikisi de sonuçlanmaz
				assertThrows(TimeoutException.class, () -> accept.get(1, TimeUnit.SECONDS));
				assertThrows(TimeoutException.class, () -> send.get(1, TimeUnit.SECONDS));
				return List.of(accept, send);
			});

			responses.get(0).get(10, TimeUnit.SECONDS).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("JOIN_REQUEST_CHANGED"));
			responses.get(1).get(10, TimeUnit.SECONDS).andExpect(status().isNotFound());
		}
		assertThat(countPending(ad)).isZero();
	}

	@Test
	@DisplayName("Aynı anda kapatma, kabul ve göndermeden sonra bekleyen istek kalmaz, hiçbiri 500 almaz (FR-55)")
	void leavesNoPendingAfterClosing() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
			// Hangisinin önce işleneceği belli değildir; 8 ayrı ilanda denenir
			for (int hour = 10; hour < 18; hour++) {
				PlayerAd triedAd = testAds.add(addPaidBooking(hour));
				AdPosition triedRow = testAds.addPosition(triedAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 2);
				JoinRequest request = testAds.addRequest(triedRow, JoinRequestStatus.PENDING);
				User newPlayer = testUsers.create(UserRole.PLAYER);

				Future<ResultActions> closing = executor.submit(() -> close(triedAd));
				Future<ResultActions> accept = executor.submit(() -> change(ownerOf(triedAd), request, "accept"));
				Future<ResultActions> send = executor.submit(() -> send(newPlayer, triedAd, triedRow));

				assertThat(httpStatusOf(closing)).isEqualTo(200);
				assertThat(httpStatusOf(accept)).isIn(200, 409);
				assertThat(httpStatusOf(send)).isIn(201, 404);
				assertThat(countPending(triedAd)).isZero();
			}
		}
	}

	@Test
	@DisplayName("Aynı anda iptal ve kabulden sonra bekleyen istek kalmaz, hiçbiri 500 almaz (FR-55)")
	void leavesNoPendingAfterCancellation() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int hour = 10; hour < 18; hour++) {
				Booking tried = addPaidBooking(hour);
				PlayerAd triedAd = testAds.add(tried);
				AdPosition triedRow = testAds.addPosition(triedAd, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
				JoinRequest request = testAds.addRequest(triedRow, JoinRequestStatus.PENDING);

				Future<ResultActions> cancellation = executor.submit(() -> cancel(tried));
				Future<ResultActions> accept = executor.submit(() -> change(tried.getPlayer(), request, "accept"));

				assertThat(httpStatusOf(cancellation)).isEqualTo(200);
				assertThat(httpStatusOf(accept)).isIn(200, 409);
				assertThat(countPending(triedAd)).isZero();
				// Kabul önce de işlense sonra da işlense oyuncu iptali öğrenir
				assertThat(titlesOf(request.getPlayer())).contains("Maç iptal edildi");
			}
		}
	}

	// Yardımcılar

	/** Yeni bir oyuncunun salı günü için ödediği rezervasyon; iptal edilince iadesi yapılabilir. */
	private Booking addPaidBooking(int hour) {
		Booking paid = testBusinesses.addBooking(pitch, TurkeyTime.at(tuesday, hour));
		jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) VALUES (?, ?, 1500, 'SUCCEEDED')",
				paid.getId(), UUID.randomUUID());
		return paid;
	}

	private User ownerOf(PlayerAd ad) {
		return ad.getBooking().getPlayer();
	}

	private ResultActions close(PlayerAd ad) throws Exception {
		return mvc.perform(post("/api/ads/" + ad.getId() + "/close")
				.header("Authorization", testUsers.login(ownerOf(ad))));
	}

	private ResultActions cancel(Booking booking) throws Exception {
		return mvc.perform(post("/api/bookings/" + booking.getId() + "/cancel")
				.header("Authorization", testUsers.login(booking.getPlayer())));
	}

	private ResultActions cancelByBusiness() throws Exception {
		return mvc.perform(post("/api/bookings/" + booking.getId() + "/staff-cancel")
				.header("Authorization", testUsers.login(business.getOwner()))
				.contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Zemin bakımı\"}"));
	}

	private ResultActions send(User user, PlayerAd ad, AdPosition row) throws Exception {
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

	private int httpStatusOf(Future<ResultActions> response) throws Exception {
		return response.get(30, TimeUnit.SECONDS).andReturn().getResponse().getStatus();
	}

	private String statusOf(JoinRequest request) {
		return jdbc.queryForObject("SELECT status FROM join_requests WHERE id = ?", String.class, request.getId());
	}

	private int countPending(PlayerAd ad) {
		return jdbc.queryForObject("SELECT count(*) FROM join_requests WHERE ad_id = ? AND status = 'PENDING'",
				Integer.class, ad.getId());
	}

	/** Kişiye giden bildirimlerin başlıkları. */
	private List<String> titlesOf(User user) {
		return jdbc.queryForList("SELECT title FROM notifications WHERE user_id = ? ORDER BY id", String.class,
				user.getId());
	}

}
