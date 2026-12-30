package com.sahabul.integration.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Business;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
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
import com.sahabul.support.TestComplaints;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class,
		TestComplaints.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ComplaintRaceTest {

	private static final String SPAM = "{\"reason\": \"SPAM\"}";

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
	private TestComplaints testComplaints;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private final ExecutorService executor = Executors.newFixedThreadPool(8);

	private String adminLogin;

	private Pitch pitch;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		adminLogin = testUsers.login(testUsers.create(UserRole.ADMIN));
		Business business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@AfterEach
	void stopThreads() {
		executor.shutdownNow();
	}

	// Kilidi bekleme

	@Test
	@DisplayName("İçerik kaldırılırken gelen şikâyet bekler, sonra 404 alır ve kaydedilmez (FR-62)")
	void complaintWaitsForRemoval() throws Exception {
		Review review = testBusinesses.addReview(pitch, 1);
		ReviewReply reply = addReply(testBusinesses.addReview(pitch, 2));
		AdPosition row = addAd(20);
		String login = testUsers.login(testUsers.create(UserRole.PLAYER));

		List<Future<Integer>> responses = transactions.execute(transaction -> {
			lockContents();
			List<Future<Integer>> waiting = List.of(
					executor.submit(() -> send(login, "/api/reviews/" + review.getId() + "/complaints", SPAM)),
					executor.submit(() -> send(login, "/api/replies/" + reply.getId() + "/complaints", SPAM)),
					executor.submit(() -> send(login, "/api/ads/" + row.getAd().getId() + "/complaints", SPAM)));
			assertStillWaiting(waiting);
			jdbc.update("UPDATE reviews SET removed_at = now() WHERE id = ?", review.getId());
			jdbc.update("UPDATE review_replies SET removed_at = now() WHERE id = ?", reply.getId());
			jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'REMOVED'");
			return waiting;
		});

		assertThat(statusesOf(responses)).containsExactly(404, 404, 404);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM complaints", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Kaldırma kilidi bekler; o sırada gelen şikâyeti kapatır, kabul edilen isteği düşürmez (FR-63)")
	void removalSeesLatestState() throws Exception {
		Review review = testBusinesses.addReview(pitch, 1);
		AdPosition row = addAd(20);
		JoinRequest request = testAds.addRequest(row, JoinRequestStatus.PENDING);
		Complaint ofReview = testComplaints.add(review);
		Complaint ofAd = testComplaints.add(row.getAd());

		List<Future<Integer>> responses = transactions.execute(transaction -> {
			lockContents();
			List<Future<Integer>> waiting = List.of(executor.submit(() -> remove(ofReview)),
					executor.submit(() -> remove(ofAd)));
			assertStillWaiting(waiting);
			testComplaints.add(review);
			testComplaints.add(row.getAd());
			jdbc.update("UPDATE join_requests SET status = 'ACCEPTED' WHERE id = ?", request.getId());
			return waiting;
		});

		assertThat(statusesOf(responses)).containsExactly(200, 200);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM complaints WHERE result = 'CONTENT_REMOVED'",
				Integer.class)).isEqualTo(4);
		assertThat(jdbc.queryForObject("SELECT status FROM join_requests", String.class)).isEqualTo("ACCEPTED");
	}

	@Test
	@DisplayName("Şikâyet sonuçlandırılırken gelen ret ve kaldırma bekler, sonra 409 alır; içerik değişmez (FR-63)")
	void decisionWaitsForOtherDecision() throws Exception {
		Complaint ofReview = testComplaints.add(testBusinesses.addReview(pitch, 1));
		AdPosition row = addAd(20);
		Complaint ofAd = testComplaints.add(row.getAd());

		List<Future<Integer>> responses = transactions.execute(transaction -> {
			lockContents();
			List<Future<Integer>> waiting = List.of(executor.submit(() -> reject(ofReview)),
					executor.submit(() -> remove(ofReview)), executor.submit(() -> remove(ofAd)));
			assertStillWaiting(waiting);
			jdbc.update("UPDATE complaints SET result = 'REJECTED', resolved_at = now()");
			return waiting;
		});

		assertThat(statusesOf(responses)).containsExactly(409, 409, 409);
		assertThat(jdbc.queryForObject("SELECT count(removed_at) FROM reviews", Integer.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT status FROM player_ads", String.class)).isEqualTo("OPEN");
	}

	// Aynı anda gelen işlemler

	@Test
	@DisplayName("Aynı kişinin aynı anda gönderdiği 8 şikâyetin hepsi 204 alır, tek kayıt kalır (FR-62)")
	void savesOneComplaint() throws Exception {
		String address = "/api/reviews/" + testBusinesses.addReview(pitch, 1).getId() + "/complaints";
		String login = testUsers.login(testUsers.create(UserRole.PLAYER));

		List<Future<Integer>> responses = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			responses.add(executor.submit(() -> send(login, address, SPAM)));
		}

		assertThat(statusesOf(responses)).containsOnly(204);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM complaints", Integer.class)).isEqualTo(1);
	}

	@Test
	@DisplayName("Aynı anda gelen kaldırma, şikâyet, cevap ve ilan kapatmadan sonra bekleyen şikâyet kalmaz (FR-63)")
	void leavesNoPendingComplaint() throws Exception {
		// Hangisinin önce işleneceği belli değildir; 8 ayrı yorum ve ilanda denenir
		for (int hour = 10; hour < 18; hour++) {
			Review review = testBusinesses.addReview(pitch, 1);
			AdPosition row = addAd(hour);
			Complaint ofReview = testComplaints.add(review);
			Complaint ofAd = testComplaints.add(row.getAd());
			String adOwnerLogin = testUsers.login(row.getAd().getBooking().getPlayer());
			String login = testUsers.login(testUsers.create(UserRole.PLAYER));
			String reviewAddress = "/api/reviews/" + review.getId();
			String adAddress = "/api/ads/" + row.getAd().getId();

			List<Future<Integer>> removals = List.of(executor.submit(() -> remove(ofReview)),
					executor.submit(() -> remove(ofAd)));
			List<Future<Integer>> others = List.of(
					executor.submit(() -> send(login, reviewAddress + "/complaints", SPAM)),
					executor.submit(() -> send(login, reviewAddress + "/replies", "{\"text\": \"Katılıyorum.\"}")),
					executor.submit(() -> send(login, adAddress + "/complaints", SPAM)),
					executor.submit(() -> send(adOwnerLogin, adAddress + "/close", "")));

			assertThat(statusesOf(removals)).containsExactly(200, 200);
			assertThat(statusesOf(others)).allMatch(status -> status < 500);
			assertThat(countPending()).isZero();
			assertThat(jdbc.queryForObject("SELECT close_reason FROM player_ads WHERE id = ?", String.class,
					row.getAd().getId())).isEqualTo("REMOVED");
		}
	}

	@Test
	@DisplayName("Aynı şikâyete aynı anda gelen iki kaldırma ve bir retten yalnız biri geçerli olur (FR-63)")
	void acceptsOneDecision() throws Exception {
		for (int i = 0; i < 8; i++) {
			Review review = testBusinesses.addReview(pitch, 1);
			Complaint complaint = testComplaints.add(review);

			List<Integer> statuses = statusesOf(List.of(executor.submit(() -> remove(complaint)),
					executor.submit(() -> reject(complaint)), executor.submit(() -> remove(complaint))));

			assertThat(statuses).filteredOn(status -> status == 409).hasSize(2);
			String result = jdbc.queryForObject("SELECT result FROM complaints WHERE id = ?", String.class,
					complaint.getId());
			boolean removed = jdbc.queryForObject("SELECT removed_at IS NOT NULL FROM reviews WHERE id = ?",
					Boolean.class, review.getId());
			assertThat(result).isEqualTo(removed ? "CONTENT_REMOVED" : "REJECTED");
		}
	}

	@Test
	@DisplayName("Aynı anda gelen çapraz şikâyetler, askıya almalar ve ilan kaldırma 500 almaz (FR-63, FR-71)")
	void removesAdWhileSuspending() throws Exception {
		for (int hour = 10; hour < 18; hour++) {
			AdPosition firstRow = addAd(hour);
			AdPosition secondRow = addAd(TurkeyTime.at(tuesday.plusDays(1), hour));
			User first = firstRow.getAd().getBooking().getPlayer();
			User second = secondRow.getAd().getBooking().getPlayer();
			testAds.addRequest(firstRow, second, JoinRequestStatus.PENDING);
			testAds.addRequest(secondRow, first, JoinRequestStatus.PENDING);
			Complaint complaint = testComplaints.add(firstRow.getAd());
			String firstLogin = testUsers.login(first);
			String secondLogin = testUsers.login(second);
			String firstAd = "/api/ads/" + firstRow.getAd().getId();
			String secondAd = "/api/ads/" + secondRow.getAd().getId();

			List<Integer> statuses = statusesOf(List.of(
					executor.submit(() -> send(firstLogin, secondAd + "/complaints", SPAM)),
					executor.submit(() -> send(secondLogin, firstAd + "/complaints", SPAM)),
					executor.submit(() -> send(adminLogin, "/api/admin/users/" + first.getId() + "/suspend", "")),
					executor.submit(() -> send(adminLogin, "/api/admin/users/" + second.getId() + "/suspend", "")),
					executor.submit(() -> remove(complaint))));

			assertThat(statuses).allMatch(status -> status < 500);
			assertThat(jdbc.queryForObject("SELECT count(*) FROM complaints WHERE ad_id = ? AND result IS NULL",
					Integer.class, firstRow.getAd().getId())).isZero();
		}
	}

	// Yardımcılar

	private AdPosition addAd(int hour) {
		return addAd(TurkeyTime.at(tuesday, hour));
	}

	/** Yeni bir oyuncunun rezervasyonuna, üç forvet arayan açık ilan kaydeder; ilanın satırını döndürür. */
	private AdPosition addAd(Instant startsAt) {
		return testAds.addPosition(testAds.add(testBusinesses.addBooking(pitch, startsAt)), PlayerPosition.FORWARD,
				PlayerLevel.ADVANCED, 3);
	}

	private ReviewReply addReply(Review review) {
		return testBusinesses.addReply(review, testUsers.create(UserRole.PLAYER), "Katılıyorum.");
	}

	/** Bütün yorum ve ilanları, içinde olunan transaction bitene kadar kilitler. */
	private void lockContents() {
		jdbc.queryForList("SELECT id FROM reviews FOR UPDATE");
		jdbc.queryForList("SELECT id FROM player_ads FOR UPDATE");
	}

	private void assertStillWaiting(List<Future<Integer>> responses) {
		for (Future<Integer> response : responses) {
			assertThrows(TimeoutException.class, () -> response.get(1, TimeUnit.SECONDS));
		}
	}

	private int remove(Complaint complaint) throws Exception {
		return send(adminLogin, "/api/admin/complaints/" + complaint.getId() + "/remove-content", "");
	}

	private int reject(Complaint complaint) throws Exception {
		return send(adminLogin, "/api/admin/complaints/" + complaint.getId() + "/reject", "");
	}

	/** İsteğin HTTP durumunu döndürür. */
	private int send(String login, String address, String body) throws Exception {
		return mvc.perform(post(address).header("Authorization", login).contentType(MediaType.APPLICATION_JSON)
				.content(body)).andReturn().getResponse().getStatus();
	}

	private List<Integer> statusesOf(List<Future<Integer>> responses) throws Exception {
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> response : responses) {
			statuses.add(response.get(30, TimeUnit.SECONDS));
		}
		return statuses;
	}

	private int countPending() {
		return jdbc.queryForObject("SELECT count(*) FROM complaints WHERE result IS NULL", Integer.class);
	}

}
