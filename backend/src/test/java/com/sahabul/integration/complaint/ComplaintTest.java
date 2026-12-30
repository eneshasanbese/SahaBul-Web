package com.sahabul.integration.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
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
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ComplaintTest {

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
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private LocalDate tuesday;

	private Review review;

	/** Yorumu yazan oyuncu. */
	private User reviewer;

	/** Yorumu yazanın kendi yorumuna cevabı. */
	private ReviewReply playerReply;

	private ReviewReply businessReply;

	/** Hiçbir içeriği yazmamış oyuncu. */
	private User player;

	/** Her test pazartesi öğlen başlar; yorumun bir oyuncu, bir işletme cevabı vardır. */
	@BeforeEach
	void saveReview() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		review = testBusinesses.addReview(pitch, 4);
		reviewer = review.getBooking().getPlayer();
		playerReply = testBusinesses.addReply(review, reviewer, "Işıklar da iyiydi.");
		businessReply = testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");
		player = testUsers.create(UserRole.PLAYER);
	}

	// Yorum ve cevap

	@Test
	@DisplayName("Oyuncu yorumu, oyuncu cevabını ve işletme cevabını şikâyet eder (FR-62)")
	void playerComplains() throws Exception {
		complain(player, review).andExpect(status().isNoContent());
		complain(player, playerReply).andExpect(status().isNoContent());
		complain(player, businessReply).andExpect(status().isNoContent());

		assertThat(jdbc.queryForList("SELECT review_id FROM complaints WHERE review_id IS NOT NULL", Long.class))
				.containsExactly(review.getId());
		assertThat(jdbc.queryForList("SELECT reply_id FROM complaints WHERE reply_id IS NOT NULL ORDER BY id",
				Long.class)).containsExactly(playerReply.getId(), businessReply.getId());
	}

	@Test
	@DisplayName("Şikâyet; neden, boşluksuz açıklama ve kişinin o günkü adıyla bekleyen olarak kaydedilir (FR-62)")
	void savesComplaint() throws Exception {
		send(player, "reviews", review.getId(),
				"{\"reason\": \"MISLEADING\", \"description\": \"  Bu sahada hiç oynamamış. \"}")
				.andExpect(status().isNoContent());

		Map<String, Object> complaint = jdbc.queryForMap("SELECT * FROM complaints");
		assertThat(complaint).containsEntry("reporter_id", player.getId())
				.containsEntry("reporter_name", player.getFullName())
				.containsEntry("reason", "MISLEADING")
				.containsEntry("description", "Bu sahada hiç oynamamış.")
				.containsEntry("result", null);
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Kişi kendi yorumunu ve cevabını şikâyet edemez, yorumundaki işletme cevabını eder (FR-62)")
	void rejectsOwnContent() throws Exception {
		assertDenied(complain(reviewer, review), "ACCESS_DENIED");
		assertDenied(complain(reviewer, playerReply), "ACCESS_DENIED");

		assertThat(countComplaints()).isZero();
		complain(reviewer, businessReply).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Aynı içeriğe ikinci şikâyet 204 alır ama ilk kayıt değişmez (FR-62)")
	void keepsFirstComplaint() throws Exception {
		AdPosition row = addAd(20);
		complain(player, review);
		complain(player, playerReply);
		complain(player, row.getAd());

		String otherReason = "{\"reason\": \"OTHER\", \"description\": \"Yeni açıklama\"}";
		send(player, "reviews", review.getId(), otherReason).andExpect(status().isNoContent());
		send(player, "replies", playerReply.getId(), otherReason).andExpect(status().isNoContent());
		send(player, "ads", row.getAd().getId(), otherReason).andExpect(status().isNoContent());

		assertThat(jdbc.queryForList("SELECT reason FROM complaints", String.class))
				.containsExactly("SPAM", "SPAM", "SPAM");
	}

	@Test
	@DisplayName("Sahip ve çalışan sahasındaki yorumu ve oyuncu cevabını şikâyet eder, işletmeninkini edemez (FR-62)")
	void staffComplains() throws Exception {
		for (User user : List.of(business.getOwner(), testBusinesses.hire(business))) {
			complain(user, review).andExpect(status().isNoContent());
			complain(user, playerReply).andExpect(status().isNoContent());
			assertDenied(complain(user, businessReply), "ACCESS_DENIED");
		}

		assertThat(countComplaints()).isEqualTo(4);
	}

	@Test
	@DisplayName("Başka işletmenin sahibi ve çalışanı, onaysız sahip ve sahibi askıdaki çalışan şikâyet edemez (FR-62)")
	void rejectsOtherStaff() throws Exception {
		Business otherBusiness = testBusinesses.create();
		User employee = testBusinesses.hire(business);

		assertDenied(complain(otherBusiness.getOwner(), review), "ACCESS_DENIED");
		assertDenied(complain(testBusinesses.hire(otherBusiness), playerReply), "ACCESS_DENIED");
		assertDenied(complain(testBusinesses.create(BusinessStatus.PENDING).getOwner(), review),
				"BUSINESS_NOT_APPROVED");
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", business.getOwner().getId());
		assertDenied(complain(employee, review), "OWNER_SUSPENDED");

		assertThat(countComplaints()).isZero();
	}

	@Test
	@DisplayName("Yayından kaldırılmış sahanın yorumunu oyuncu şikâyet edemez, sahibi eder (FR-62)")
	void checksPitchVisibility() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");

		complain(player, review).andExpect(status().isNotFound());
		complain(player, playerReply).andExpect(status().isNotFound());
		complain(business.getOwner(), review).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Kaldırılmış yorum, onun cevabı, kaldırılmış cevap ve olmayan kayıt şikâyet edilemez (FR-62)")
	void rejectsRemovedContent() throws Exception {
		jdbc.update("UPDATE review_replies SET removed_at = now() WHERE id = ?", playerReply.getId());
		complain(player, playerReply).andExpect(status().isNotFound());

		jdbc.update("UPDATE reviews SET removed_at = now()");
		complain(player, review).andExpect(status().isNotFound());
		complain(player, businessReply).andExpect(status().isNotFound());
		for (String type : List.of("reviews", "replies", "ads")) {
			send(player, type, 0L, "{\"reason\": \"SPAM\"}").andExpect(status().isNotFound());
		}

		assertThat(countComplaints()).isZero();
	}

	@Test
	@DisplayName("Oyuncuyken yazdığı yorum ve cevabı, o işletmeye çalışan olan kişi şikâyet edemez (FR-62)")
	void remembersAuthorAfterRoleChange() throws Exception {
		Review otherReview = testBusinesses.addReview(pitch, 1);
		jdbc.update("UPDATE users SET role = 'EMPLOYEE' WHERE id = ?", reviewer.getId());
		testBusinesses.hire(business, reviewer);

		assertDenied(complain(reviewer, review), "ACCESS_DENIED");
		assertDenied(complain(reviewer, playerReply), "ACCESS_DENIED");
		complain(reviewer, otherReview).andExpect(status().isNoContent());
	}

	// İlan

	@Test
	@DisplayName("Açık ve dolmuş ilan şikâyet edilir; kişi kendi ilanını kapalıyken de şikâyet edemez (FR-62)")
	void complainsAboutAd() throws Exception {
		AdPosition open = addAd(18);
		AdPosition full = addAd(20);
		jdbc.update("UPDATE player_ads SET status = 'FULL' WHERE id = ?", full.getAd().getId());

		complain(player, open.getAd()).andExpect(status().isNoContent());
		complain(player, full.getAd()).andExpect(status().isNoContent());
		assertDenied(complain(ownerOf(open), open.getAd()), "ACCESS_DENIED");
		closeAd(open, "OWNER");
		assertDenied(complain(ownerOf(open), open.getAd()), "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Kapatılmış ilanı yalnız ona isteği olan oyuncu şikâyet eder (FR-62)")
	void complainsAboutClosedAd() throws Exception {
		AdPosition row = addAd(20);
		User sender = testAds.addRequest(row, JoinRequestStatus.REJECTED).getPlayer();
		closeAd(row, "OWNER");

		complain(sender, row.getAd()).andExpect(status().isNoContent());
		complain(player, row.getAd()).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Maça 29 dakika kalan ilanı yalnız ona isteği olan oyuncu şikâyet eder (FR-55, FR-62)")
	void complainsAboutExpiredAd() throws Exception {
		AdPosition row = addAd(20);
		User sender = testAds.addRequest(row, JoinRequestStatus.PENDING).getPlayer();
		clock.set(slot(20).minus(Duration.ofMinutes(29)));

		complain(sender, row.getAd()).andExpect(status().isNoContent());
		complain(player, row.getAd()).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Yöneticinin kaldırdığı ilanı isteği olan oyuncu da şikâyet edemez (FR-62)")
	void rejectsRemovedAd() throws Exception {
		AdPosition row = addAd(20);
		User sender = testAds.addRequest(row, JoinRequestStatus.ACCEPTED).getPlayer();
		closeAd(row, "REMOVED");

		complain(sender, row.getAd()).andExpect(status().isNotFound());

		adDetail(sender, row).andExpect(status().isOk())
				.andExpect(jsonPath("$.complainable").value(false))
				.andExpect(jsonPath("$.complained").value(false));
	}

	// Alanların kontrolü

	@Test
	@DisplayName("Neden seçilmeden şikâyet edilemez, tanınmayan neden reddedilir (FR-62)")
	void needsReason() throws Exception {
		send(player, "reviews", review.getId(), "{\"description\": \"Açıklama\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("reason"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Bir neden seç."));
		send(player, "reviews", review.getId(), "{\"reason\": \"BORING\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

		assertThat(countComplaints()).isZero();
	}

	@Test
	@DisplayName("Açıklama en çok 300 karakterdir (FR-62)")
	void limitsDescription() throws Exception {
		String body = "{\"reason\": \"SPAM\", \"description\": \"%s\"}";

		send(player, "reviews", review.getId(), body.formatted("ğ".repeat(301))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].field").value("description"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Açıklama en çok 300 karakter olabilir."));
		send(player, "reviews", review.getId(), body.formatted("ğ".repeat(300))).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Yalnız boşluktan oluşan açıklama yazılmamış sayılır (FR-62)")
	void ignoresBlankDescription() throws Exception {
		send(player, "reviews", review.getId(), "{\"reason\": \"SPAM\", \"description\": \"   \"}")
				.andExpect(status().isNoContent());

		assertThat(jdbc.queryForMap("SELECT description FROM complaints")).containsEntry("description", null);
	}

	// Şikâyet alanları

	@Test
	@DisplayName("Oyuncu başkasının yorumunu ve cevaplarını şikâyet edebilir görünür, kendi yazdığını edemez (FR-62)")
	void showsFlagsToPlayers() throws Exception {
		assertFlags(player, true, false, true, true);
		assertFlags(reviewer, false, false, false, true);
	}

	@Test
	@DisplayName("Sahip ve çalışan kendi sahasında işletme cevabı dışındakileri şikâyet edebilir görünür (FR-62)")
	void showsFlagsToStaff() throws Exception {
		assertFlags(business.getOwner(), true, false, true, false);
		assertFlags(testBusinesses.hire(business), true, false, true, false);
	}

	@Test
	@DisplayName("Girişsiz kişi, yönetici, başka sahip ve onaysız sahip yorumları görür ama şikâyet edemez (FR-62)")
	void hidesFlagsFromOthers() throws Exception {
		assertFlags(null, false, false, false, false);
		assertFlags(testUsers.create(UserRole.ADMIN), false, false, false, false);
		assertFlags(testBusinesses.create().getOwner(), false, false, false, false);
		assertFlags(testBusinesses.create(BusinessStatus.PENDING).getOwner(), false, false, false, false);
	}

	@Test
	@DisplayName("Şikâyet edilen yorum ve cevap yalnız şikâyet edene işaretli görünür (FR-62)")
	void marksComplained() throws Exception {
		complain(player, review);
		complain(player, businessReply);

		assertFlags(player, false, true, true, false);
		reviews(player).andExpect(jsonPath("$.reviews.items[0].replies[*].complained", contains(false, true)));
		reviews(reviewer).andExpect(jsonPath("$.reviews.items[0].complained").value(false))
				.andExpect(jsonPath("$.reviews.items[0].replies[*].complained", everyItem(is(false))));
	}

	@Test
	@DisplayName("Saha sayfasında ve cevap yazınca dönen yorumda da şikâyet alanları doğrudur (FR-62)")
	void showsFlagsInOtherResponses() throws Exception {
		complain(player, review);

		mvc.perform(get("/api/pitches/" + pitch.getId()).header("Authorization", testUsers.login(player)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.latestReviews[0].complained").value(true))
				.andExpect(jsonPath("$.latestReviews[0].replies[*].complainable", contains(true, true)));
		mvc.perform(post("/api/reviews/" + review.getId() + "/replies")
				.header("Authorization", testUsers.login(player)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\": \"Katılmıyorum.\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.complained").value(true))
				.andExpect(jsonPath("$.replies[*].complainable", contains(true, true, false)));
	}

	@Test
	@DisplayName("Rezervasyondaki yorumun cevabı, saha yayından kalkınca şikâyet edilebilir görünmez (FR-62)")
	void showsFlagsInBooking() throws Exception {
		booking().andExpect(jsonPath("$.review.complainable").value(false))
				.andExpect(jsonPath("$.review.replies[*].complainable", contains(false, true)));

		jdbc.update("UPDATE pitches SET is_published = false");
		booking().andExpect(jsonPath("$.review.replies[*].complainable", contains(false, false)));
	}

	@Test
	@DisplayName("İlan ayrıntısı şikâyet alanlarını gösterir; istek göndermek onları değiştirmez (FR-62)")
	void showsFlagsOfAd() throws Exception {
		AdPosition row = addAd(20);
		adDetail(ownerOf(row), row).andExpect(jsonPath("$.complainable").value(false))
				.andExpect(jsonPath("$.complained").value(false));
		adDetail(player, row).andExpect(jsonPath("$.complainable").value(true))
				.andExpect(jsonPath("$.complained").value(false));

		complain(player, row.getAd());
		mvc.perform(post("/api/ads/" + row.getAd().getId() + "/requests")
				.header("Authorization", testUsers.login(player)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"positionId\": " + row.getId() + "}")).andExpect(status().isCreated());

		adDetail(player, row).andExpect(jsonPath("$.complainable").value(false))
				.andExpect(jsonPath("$.complained").value(true));
	}

	@ParameterizedTest
	@ValueSource(strings = {"PLAYER", "OWNER", "EMPLOYEE", "ANONYMOUS"})
	@DisplayName("Yorum sayısı artınca yorum listesinin sorgu sayısı artmaz")
	void usesSameQueryCount(String viewer) throws Exception {
		User user = switch (viewer) {
			case "PLAYER" -> player;
			case "OWNER" -> business.getOwner();
			case "EMPLOYEE" -> testBusinesses.hire(business);
			default -> null;
		};
		String login = user == null ? null : testUsers.login(user);
		addReviews(2);
		// İlk istek oturumun son kullanım zamanını da yazabilir; sayıma girmez
		countQueries(login);

		long queriesForThree = countQueries(login);
		addReviews(6);

		assertThat(countQueries(login)).isEqualTo(queriesForThree);
	}

	// Yardımcılar

	private Instant slot(int hour) {
		return TurkeyTime.at(tuesday, hour);
	}

	/** Yeni bir oyuncunun rezervasyonuna, üç forvet arayan açık ilan kaydeder; ilanın satırını döndürür. */
	private AdPosition addAd(int hour) {
		return testAds.addPosition(testAds.add(testBusinesses.addBooking(pitch, slot(hour))), PlayerPosition.FORWARD,
				PlayerLevel.ADVANCED, 3);
	}

	private User ownerOf(AdPosition row) {
		return row.getAd().getBooking().getPlayer();
	}

	private void closeAd(AdPosition row, String reason) {
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = ? WHERE id = ?", reason,
				row.getAd().getId());
	}

	/** Oyuncu cevabı olan yorumlar kaydeder. */
	private void addReviews(int count) {
		for (int i = 0; i < count; i++) {
			Review newReview = testBusinesses.addReview(pitch, 5);
			testBusinesses.addReply(newReview, testUsers.create(UserRole.PLAYER), "Katılıyorum.");
		}
	}

	private ResultActions complain(User user, Review review) throws Exception {
		return send(user, "reviews", review.getId(), "{\"reason\": \"SPAM\"}");
	}

	private ResultActions complain(User user, ReviewReply reply) throws Exception {
		return send(user, "replies", reply.getId(), "{\"reason\": \"SPAM\"}");
	}

	private ResultActions complain(User user, PlayerAd ad) throws Exception {
		return send(user, "ads", ad.getId(), "{\"reason\": \"SPAM\"}");
	}

	private ResultActions send(User user, String type, Long id, String body) throws Exception {
		return mvc.perform(post("/api/" + type + "/" + id + "/complaints")
				.header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** {@code user} null ise istek girişsiz gönderilir. */
	private ResultActions reviews(User user) throws Exception {
		return reviews(user == null ? null : testUsers.login(user));
	}

	private ResultActions reviews(String login) throws Exception {
		String address = "/api/pitches/" + pitch.getId() + "/reviews";
		return mvc.perform(login == null ? get(address) : get(address).header("Authorization", login));
	}

	/** Kişinin gördüğü yorumun iki alanına, oyuncu ve işletme cevabının şikâyet edilebilirliğine bakar. */
	private void assertFlags(User user, boolean reviewComplainable, boolean reviewComplained,
			boolean playerReplyComplainable, boolean businessReplyComplainable) throws Exception {
		reviews(user).andExpect(status().isOk())
				.andExpect(jsonPath("$.reviews.items[0].complainable").value(reviewComplainable))
				.andExpect(jsonPath("$.reviews.items[0].complained").value(reviewComplained))
				.andExpect(jsonPath("$.reviews.items[0].replies[*].complainable",
						contains(playerReplyComplainable, businessReplyComplainable)));
	}

	/** Yorumu yazan oyuncunun rezervasyonu. */
	private ResultActions booking() throws Exception {
		return mvc.perform(get("/api/bookings/" + review.getBooking().getId())
				.header("Authorization", testUsers.login(reviewer))).andExpect(status().isOk());
	}

	private ResultActions adDetail(User user, AdPosition row) throws Exception {
		return mvc.perform(get("/api/ads/" + row.getAd().getId()).header("Authorization", testUsers.login(user)));
	}

	private void assertDenied(ResultActions response, String code) throws Exception {
		response.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(code));
	}

	private int countComplaints() {
		return jdbc.queryForObject("SELECT count(*) FROM complaints", Integer.class);
	}

	private int countNotifications() {
		return jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
	}

	private long countQueries(String login) throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		reviews(login).andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

}
