package com.sahabul.integration.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class,
		TestComplaints.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ComplaintAdminTest {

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
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private String adminLogin;

	private Business business;

	private Pitch pitch;

	private LocalDate tuesday;

	private Review review;

	private ReviewReply playerReply;

	private ReviewReply businessReply;

	/** Her test pazartesi öğlen başlar; yorumun bir oyuncu, bir işletme cevabı vardır. */
	@BeforeEach
	void saveReview() {
		jdbc.execute("TRUNCATE users CASCADE");
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		adminLogin = testUsers.login(testUsers.create(UserRole.ADMIN));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		review = testBusinesses.addReview(pitch, 4);
		playerReply = testBusinesses.addReply(review, testUsers.create(UserRole.PLAYER), "Katılıyorum.");
		businessReply = testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");
	}

	// Liste

	@Test
	@DisplayName("Bekleyen şikâyetler eskiden yeniye, aynı anda gelenler kayıt sırasıyla listelenir (FR-62)")
	void listsPending() throws Exception {
		Complaint newest = addComplaint("2026-12-22T09:00:00Z");
		Complaint first = addComplaint("2026-12-20T09:00:00Z");
		Complaint second = addComplaint("2026-12-20T09:00:00Z");
		setResolved(addComplaint("2026-12-19T09:00:00Z"), "2026-12-21T09:00:00Z");

		list("status=PENDING").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(idOf(first), idOf(second), idOf(newest))))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Sonuçlanan şikâyetler sonuç tarihine göre yeniden eskiye listelenir (FR-62)")
	void listsResolved() throws Exception {
		Complaint first = addComplaint("2026-12-19T09:00:00Z");
		Complaint second = addComplaint("2026-12-18T09:00:00Z");
		Complaint oldest = addComplaint("2026-12-20T09:00:00Z");
		addComplaint("2026-12-17T09:00:00Z");
		setResolved(oldest, "2026-12-21T09:00:00Z");
		setResolved(first, "2026-12-22T09:00:00Z");
		setResolved(second, "2026-12-22T09:00:00Z");

		list("status=RESOLVED")
				.andExpect(jsonPath("$.items[*].id", contains(idOf(second), idOf(first), idOf(oldest))))
				.andExpect(jsonPath("$.items[0].result").value("REJECTED"))
				.andExpect(jsonPath("$.items[0].resolvedAt").value("2026-12-22T09:00:00Z"));
	}

	@Test
	@DisplayName("Liste içeriğin türüne göre filtrelenir; bekleyen sayısı filtreden etkilenmez (FR-62, FR-75)")
	void filtersByType() throws Exception {
		Complaint ofReview = testComplaints.add(review);
		Complaint ofReply = testComplaints.add(playerReply);
		Complaint ofAd = testComplaints.add(addAd(20).getAd());
		Complaint resolvedOfAd = testComplaints.add(addAd(21).getAd());
		setResolved(resolvedOfAd, "2026-12-22T09:00:00Z");

		assertFound("status=PENDING", ofReview, ofReply, ofAd);
		assertFound("status=PENDING&type=REVIEW", ofReview);
		assertFound("status=PENDING&type=REPLY", ofReply);
		assertFound("status=PENDING&type=AD", ofAd);
		assertFound("status=RESOLVED&type=AD", resolvedOfAd);
		list("status=RESOLVED&type=REVIEW").andExpect(jsonPath("$.items", hasSize(0)));
		mvc.perform(get("/api/admin/complaints/pending-count").header("Authorization", adminLogin))
				.andExpect(status().isOk()).andExpect(jsonPath("$.count").value(3));
	}

	@Test
	@DisplayName("Liste sayfalara bölünür; durum gönderilmezse 400 döner (FR-62)")
	void pages() throws Exception {
		Complaint first = testComplaints.add(review);
		Complaint second = testComplaints.add(review);
		Complaint third = testComplaints.add(review);

		list("status=PENDING&size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(first), idOf(second))))
				.andExpect(jsonPath("$.totalItems").value(3));
		list("status=PENDING&size=2&page=1").andExpect(jsonPath("$.items[*].id", contains(idOf(third))))
				.andExpect(jsonPath("$.hasNext").value(false));
		list("type=AD").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Kartta içeriği yazan ve metni görünür; işletme cevabının yazanı işletmenin adıdır (FR-62)")
	void showsCards() throws Exception {
		testComplaints.add(review);
		testComplaints.add(playerReply);
		testComplaints.add(businessReply);

		list("status=PENDING")
				.andExpect(jsonPath("$.items[*].type", contains("REVIEW", "REPLY", "REPLY")))
				.andExpect(jsonPath("$.items[*].authorName", contains(review.getBooking().getPlayer().getFullName(),
						playerReply.getAuthor().getFullName(), "Örnek Halı Saha")))
				.andExpect(jsonPath("$.items[*].text",
						contains("Zemin çok iyi.", "Katılıyorum.", "Teşekkür ederiz.")))
				.andExpect(jsonPath("$.items[0].startsAt").isEmpty());
	}

	@Test
	@DisplayName("Notsuz ilanın kartında metin yoktur; işletme adı ve maç saati yazar (FR-62)")
	void showsAdCard() throws Exception {
		AdPosition row = addAd(20);
		testComplaints.add(row.getAd());

		list("status=PENDING").andExpect(jsonPath("$.items[0].type").value("AD"))
				.andExpect(jsonPath("$.items[0].authorName").value(ownerOf(row).getFullName()))
				.andExpect(jsonPath("$.items[0].text").isEmpty())
				.andExpect(jsonPath("$.items[0].businessName").value("Örnek Halı Saha"))
				.andExpect(jsonPath("$.items[0].startsAt").value(slot(20).toString()));
	}

	@Test
	@DisplayName("Şikâyet eden adını değiştirince kart ve ayrıntı eski adı gösterir (FR-62)")
	void keepsReporterName() throws Exception {
		Complaint complaint = testComplaints.add(review);
		jdbc.update("UPDATE users SET full_name = 'Yeni Ad' WHERE id = ?", complaint.getReporter().getId());

		list("status=PENDING").andExpect(jsonPath("$.items[0].reporterName").value(complaint.getReporterName()));
		detail(complaint).andExpect(jsonPath("$.reporterName").value(complaint.getReporterName()));
	}

	@Test
	@DisplayName("Şikâyet sayısı artınca listenin sorgu sayısı artmaz")
	void usesSameQueryCount() throws Exception {
		addComplaintsOfEachType(2);
		// İlk istek oturumun son kullanım zamanını da yazabilir; sayıma girmez
		countQueries();

		long queriesForSix = countQueries();
		addComplaintsOfEachType(4);

		assertThat(countQueries()).isEqualTo(queriesForSix);
	}

	// Ayrıntı

	@Test
	@DisplayName("Cevap şikâyetinin ayrıntısında cevap ve bağlı olduğu yorum döner (FR-62)")
	void showsReplyDetail() throws Exception {
		Complaint complaint = testComplaints.add(businessReply);
		testComplaints.add(businessReply);
		jdbc.update("UPDATE complaints SET created_at = '2026-12-22T09:00:00Z'");
		jdbc.update("UPDATE reviews SET created_at = '2026-12-20T09:00:00Z'");
		jdbc.update("UPDATE review_replies SET created_at = '2026-12-21T08:00:00Z'");

		// Tam karşılaştırma, şikâyet edenin kimliği gibi başka alan olmadığını da denetler
		detail(complaint).andExpect(status().isOk()).andExpect(content().json("""
				{"id": %d, "type": "REPLY", "reason": "INSULT", "description": null, "reporterName": "%s",
				 "createdAt": "2026-12-22T09:00:00Z", "result": null, "resolvedAt": null,
				 "businessName": "Örnek Halı Saha", "pitchName": "A Sahası",
				 "review": {"id": %d, "authorName": "%s", "createdAt": "2026-12-20T09:00:00Z", "rating": 4,
				   "comment": "Zemin çok iyi.", "complainable": false, "complained": false, "replies": []},
				 "reply": {"id": %d, "authorName": "Örnek Halı Saha", "businessReply": true,
				   "createdAt": "2026-12-21T08:00:00Z", "text": "Teşekkür ederiz.", "complainable": false,
				   "complained": false},
				 "ad": null, "otherPendingCount": 1, "replyPendingCount": 0}"""
				.formatted(complaint.getId(), complaint.getReporterName(), review.getId(),
						review.getBooking().getPlayer().getFullName(), businessReply.getId()),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Yorumun ve cevaplarının diğer bekleyen şikâyetleri sayılır, sonuçlanan şikâyette 0 olur (FR-63)")
	void countsOtherComplaints() throws Exception {
		Complaint complaint = testComplaints.add(review);
		testComplaints.add(review);
		testComplaints.add(playerReply);
		testComplaints.add(playerReply);
		testComplaints.add(businessReply);
		setResolved(testComplaints.add(review), "2026-12-22T09:00:00Z");

		detail(complaint).andExpect(jsonPath("$.review.id").value(review.getId()))
				.andExpect(jsonPath("$.reply").isEmpty())
				.andExpect(jsonPath("$.ad").isEmpty())
				.andExpect(jsonPath("$.otherPendingCount").value(1))
				.andExpect(jsonPath("$.replyPendingCount").value(3));

		reject(complaint);
		detail(complaint).andExpect(jsonPath("$.result").value("REJECTED"))
				.andExpect(jsonPath("$.otherPendingCount").value(0))
				.andExpect(jsonPath("$.replyPendingCount").value(0));
	}

	@Test
	@DisplayName("İlan şikâyetinin ayrıntısında ilanın kartı ve geçerli durumu döner (FR-55, FR-62)")
	void showsAdDetail() throws Exception {
		AdPosition row = addAd(20);
		jdbc.update("UPDATE player_ads SET note = 'Kaleci de olur.'");
		Complaint complaint = testComplaints.add(row.getAd());

		detail(complaint).andExpect(jsonPath("$.review").isEmpty())
				.andExpect(jsonPath("$.reply").isEmpty())
				.andExpect(jsonPath("$.ad.ownerName").value(ownerOf(row).getFullName()))
				.andExpect(jsonPath("$.ad.note").value("Kaleci de olur."))
				.andExpect(jsonPath("$.ad.card.id").value(row.getAd().getId()))
				.andExpect(jsonPath("$.ad.card.status").value("OPEN"))
				.andExpect(jsonPath("$.ad.card.districtName").value(business.getDistrict().getName()))
				.andExpect(jsonPath("$.ad.card.pendingRequestCount").isEmpty())
				.andExpect(jsonPath("$.ad.card.positions", hasSize(1)));

		clock.set(slot(20).minus(Duration.ofMinutes(29)));
		detail(complaint).andExpect(jsonPath("$.ad.card.status").value("CLOSED"));
	}

	// Kaldırma

	@Test
	@DisplayName("Yorum kaldırılınca yorumun ve cevaplarının bekleyen şikâyetleri aynı anda kapanır (FR-63)")
	void removesReview() throws Exception {
		Complaint complaint = testComplaints.add(review);
		Complaint second = testComplaints.add(review);
		Complaint ofPlayerReply = testComplaints.add(playerReply);
		Complaint ofBusinessReply = testComplaints.add(businessReply);
		Complaint rejected = testComplaints.add(review);
		reject(rejected);
		Complaint ofOtherReview = testComplaints.add(testBusinesses.addReview(pitch, 5));

		remove(complaint).andExpect(status().isOk())
				.andExpect(jsonPath("$.closedComplaintIds", containsInAnyOrder(idOf(complaint), idOf(second),
						idOf(ofPlayerReply), idOf(ofBusinessReply))));

		assertThat(resultOf(complaint)).isEqualTo("CONTENT_REMOVED");
		assertThat(resultOf(second)).isEqualTo("CONTENT_REMOVED");
		assertThat(resultOf(ofPlayerReply)).isEqualTo("CONTENT_REMOVED");
		assertThat(resultOf(ofBusinessReply)).isEqualTo("CONTENT_REMOVED");
		assertThat(resultOf(rejected)).isEqualTo("REJECTED");
		assertThat(resultOf(ofOtherReview)).isNull();
		assertThat(jdbc.queryForObject(
				"SELECT count(DISTINCT resolved_at) FROM complaints WHERE result = 'CONTENT_REMOVED'", Integer.class))
				.isEqualTo(1);
	}

	@Test
	@DisplayName("Kaldırılan yorum listeden, ortalamadan ve rezervasyondan çıkar; yönetici görmeyi sürdürür (FR-63)")
	void hidesRemovedReview() throws Exception {
		Complaint complaint = testComplaints.add(review);
		testBusinesses.addReview(pitch, 5);

		remove(complaint).andExpect(status().isOk());

		mvc.perform(get("/api/pitches/" + pitch.getId() + "/reviews"))
				.andExpect(jsonPath("$.averageRating").value(5.0))
				.andExpect(jsonPath("$.reviewCount").value(1))
				.andExpect(jsonPath("$.reviews.items", hasSize(1)));
		mvc.perform(get("/api/bookings/" + review.getBooking().getId())
				.header("Authorization", testUsers.login(review.getBooking().getPlayer())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.review").isEmpty());
		detail(complaint).andExpect(jsonPath("$.review.comment").value("Zemin çok iyi."))
				.andExpect(jsonPath("$.result").value("CONTENT_REMOVED"));
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Cevap kaldırılınca yorum ve diğer cevap kalır, onların şikâyetleri bekler (FR-63)")
	void removesReply() throws Exception {
		Complaint complaint = testComplaints.add(playerReply);
		Complaint second = testComplaints.add(playerReply);
		Complaint ofReview = testComplaints.add(review);
		Complaint ofOtherReply = testComplaints.add(businessReply);

		remove(complaint).andExpect(status().isOk())
				.andExpect(jsonPath("$.closedComplaintIds", contains(idOf(complaint), idOf(second))));

		mvc.perform(get("/api/pitches/" + pitch.getId() + "/reviews"))
				.andExpect(jsonPath("$.averageRating").value(4.0))
				.andExpect(jsonPath("$.reviews.items[0].replies[*].text", contains("Teşekkür ederiz.")));
		assertThat(resultOf(ofReview)).isNull();
		assertThat(resultOf(ofOtherReply)).isNull();
	}

	@Test
	@DisplayName("İlan kaldırılınca bekleyen istek düşer ve bildirim alır, kabul edilen telefonu yine görür (FR-63)")
	void removesAd() throws Exception {
		AdPosition row = addAd(20);
		JoinRequest pending = testAds.addRequest(row, JoinRequestStatus.PENDING);
		JoinRequest accepted = testAds.addRequest(row, JoinRequestStatus.ACCEPTED);
		Complaint complaint = testComplaints.add(row.getAd());
		Complaint second = testComplaints.add(row.getAd());

		remove(complaint).andExpect(status().isOk())
				.andExpect(jsonPath("$.closedComplaintIds", contains(idOf(complaint), idOf(second))));

		assertThat(adOf(row)).isEqualTo("CLOSED REMOVED");
		assertThat(statusOf(pending)).isEqualTo("DROPPED");
		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
		assertThat(titlesOf(pending.getPlayer())).containsExactly("İlan kapandı");
		assertThat(countNotifications()).isEqualTo(1);
		mvc.perform(get("/api/ads/" + row.getAd().getId())
				.header("Authorization", testUsers.login(accepted.getPlayer())))
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(ownerOf(row).getPhone()));
	}

	@Test
	@DisplayName("İlanı kaldırılan oyuncu aynı rezervasyona yeni ilan açar (FR-55)")
	void allowsNewAd() throws Exception {
		AdPosition row = addAd(20);
		remove(testComplaints.add(row.getAd())).andExpect(status().isOk());

		mvc.perform(post("/api/ads").header("Authorization", testUsers.login(ownerOf(row)))
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"bookingId": %d, "positions": [{"position": "FORWARD", "level": "ADVANCED", "neededCount": 1,
						 "feePerPerson": 0}]}""".formatted(row.getAd().getBooking().getId())))
				.andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Dolmuş ilan da kaldırılınca kapanır (FR-63)")
	void removesFullAd() throws Exception {
		AdPosition row = addAd(20);
		jdbc.update("UPDATE player_ads SET status = 'FULL'");

		remove(testComplaints.add(row.getAd())).andExpect(status().isOk());

		assertThat(adOf(row)).isEqualTo("CLOSED REMOVED");
	}

	@Test
	@DisplayName("Sahibinin kapattığı ilan kaldırılınca yalnız nedeni değişir, bildirim gitmez (FR-63)")
	void removesClosedAd() throws Exception {
		AdPosition row = addAd(20);
		JoinRequest dropped = testAds.addRequest(row, JoinRequestStatus.DROPPED);
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER'");

		remove(testComplaints.add(row.getAd())).andExpect(status().isOk());

		assertThat(adOf(row)).isEqualTo("CLOSED REMOVED");
		assertThat(statusOf(dropped)).isEqualTo("DROPPED");
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Maça 20 dakika kala kaldırılan ilanın isteği düşer, bildirim gitmez (FR-55, FR-63)")
	void removesExpiredAd() throws Exception {
		AdPosition row = addAd(20);
		JoinRequest pending = testAds.addRequest(row, JoinRequestStatus.PENDING);
		Complaint complaint = testComplaints.add(row.getAd());
		clock.set(slot(20).minus(Duration.ofMinutes(20)));

		remove(complaint).andExpect(status().isOk());

		assertThat(adOf(row)).isEqualTo("CLOSED REMOVED");
		assertThat(statusOf(pending)).isEqualTo("DROPPED");
		assertThat(countNotifications()).isZero();
	}

	// Ret

	@Test
	@DisplayName("Ret yalnız o şikâyeti kapatır; aynı kişi yeniden şikâyet edemez, başkası edebilir (FR-62, FR-63)")
	void rejectsOneComplaint() throws Exception {
		Complaint complaint = testComplaints.add(review);
		Complaint second = testComplaints.add(review);

		reject(complaint).andExpect(status().isNoContent());

		assertThat(resultOf(complaint)).isEqualTo("REJECTED");
		assertThat(resultOf(second)).isNull();
		assertThat(countRemovedReviews()).isZero();
		complain(complaint.getReporter()).andExpect(status().isNoContent());
		assertThat(countComplaints()).isEqualTo(2);
		complain(testUsers.create(UserRole.PLAYER)).andExpect(status().isNoContent());
		assertThat(countComplaints()).isEqualTo(3);
	}

	@Test
	@DisplayName("Sonuçlanmış şikâyet yeniden sonuçlandırılamaz (FR-63)")
	void keepsResult() throws Exception {
		Complaint rejected = testComplaints.add(review);
		reject(rejected);
		Complaint removed = testComplaints.add(playerReply);
		remove(removed);

		for (Complaint complaint : List.of(rejected, removed)) {
			reject(complaint).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("COMPLAINT_ALREADY_RESOLVED"))
					.andExpect(jsonPath("$.detail").value("Bu şikâyet zaten sonuçlanmış."));
			remove(complaint).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("COMPLAINT_ALREADY_RESOLVED"));
		}

		assertThat(resultOf(rejected)).isEqualTo("REJECTED");
		assertThat(resultOf(removed)).isEqualTo("CONTENT_REMOVED");
		assertThat(countRemovedReviews()).isZero();
	}

	@Test
	@DisplayName("Kaldırılmış yorumun şikâyeti de yeniden sonuçlandırılamaz (FR-63)")
	void keepsResultOfRemovedReview() throws Exception {
		Complaint complaint = testComplaints.add(review);
		remove(complaint).andExpect(status().isOk());

		reject(complaint).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("COMPLAINT_ALREADY_RESOLVED"));
		remove(complaint).andExpect(status().isConflict());

		assertThat(resultOf(complaint)).isEqualTo("CONTENT_REMOVED");
	}

	@Test
	@DisplayName("Olmayan şikâyet 404 alır (FR-62)")
	void rejectsMissingComplaint() throws Exception {
		mvc.perform(get("/api/admin/complaints/0").header("Authorization", adminLogin))
				.andExpect(status().isNotFound());
		send(0L, "reject").andExpect(status().isNotFound());
		send(0L, "remove-content").andExpect(status().isNotFound());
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

	private Complaint addComplaint(String createdAt) {
		Complaint complaint = testComplaints.add(review);
		jdbc.update("UPDATE complaints SET created_at = ?::timestamptz WHERE id = ?", createdAt, complaint.getId());
		return complaint;
	}

	/** Her türden {@code count} şikâyet. İşletme ortak olsa eksik okuma fark edilmezdi, bu yüzden ayrıdır. */
	private void addComplaintsOfEachType(int count) {
		for (int i = 0; i < count; i++) {
			testComplaints.add(testBusinesses.addReview(addPitch(), 5));
			Review repliedReview = testBusinesses.addReview(addPitch(), 5);
			testComplaints.add(
					testBusinesses.addReply(repliedReview, testUsers.create(UserRole.PLAYER), "Katılıyorum."));
			testComplaints.add(testAds.add(testBusinesses.addBooking(addPitch(), slot(20))));
		}
	}

	private Pitch addPitch() {
		return testBusinesses.addPublishedPitch(testBusinesses.create());
	}

	private void setResolved(Complaint complaint, String resolvedAt) {
		jdbc.update("UPDATE complaints SET result = 'REJECTED', resolved_at = ?::timestamptz WHERE id = ?", resolvedAt,
				complaint.getId());
	}

	private int idOf(Complaint complaint) {
		return complaint.getId().intValue();
	}

	private ResultActions list(String query) throws Exception {
		return mvc.perform(get("/api/admin/complaints?" + query).header("Authorization", adminLogin));
	}

	private void assertFound(String query, Complaint... complaints) throws Exception {
		Integer[] ids = new Integer[complaints.length];
		for (int i = 0; i < complaints.length; i++) {
			ids[i] = idOf(complaints[i]);
		}
		list(query).andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(ids)))
				.andExpect(jsonPath("$.totalItems").value(ids.length));
	}

	private ResultActions detail(Complaint complaint) throws Exception {
		return mvc.perform(get("/api/admin/complaints/" + complaint.getId()).header("Authorization", adminLogin));
	}

	private ResultActions reject(Complaint complaint) throws Exception {
		return send(complaint.getId(), "reject");
	}

	private ResultActions remove(Complaint complaint) throws Exception {
		return send(complaint.getId(), "remove-content");
	}

	private ResultActions send(Long complaintId, String action) throws Exception {
		return mvc.perform(post("/api/admin/complaints/" + complaintId + "/" + action)
				.header("Authorization", adminLogin));
	}

	/** Yorumu şikâyet eder. */
	private ResultActions complain(User user) throws Exception {
		return mvc.perform(post("/api/reviews/" + review.getId() + "/complaints")
				.header("Authorization", testUsers.login(user)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\": \"SPAM\"}"));
	}

	private String resultOf(Complaint complaint) {
		return jdbc.queryForObject("SELECT result FROM complaints WHERE id = ?", String.class, complaint.getId());
	}

	/** İlanın durumu ve kapanma nedeni, "CLOSED REMOVED" gibi. */
	private String adOf(AdPosition row) {
		return jdbc.queryForObject("SELECT status || ' ' || close_reason FROM player_ads WHERE id = ?", String.class,
				row.getAd().getId());
	}

	private String statusOf(JoinRequest request) {
		return jdbc.queryForObject("SELECT status FROM join_requests WHERE id = ?", String.class, request.getId());
	}

	private List<String> titlesOf(User user) {
		return jdbc.queryForList("SELECT title FROM notifications WHERE user_id = ?", String.class, user.getId());
	}

	private int countNotifications() {
		return jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
	}

	private int countComplaints() {
		return jdbc.queryForObject("SELECT count(*) FROM complaints", Integer.class);
	}

	private int countRemovedReviews() {
		return jdbc.queryForObject("SELECT count(removed_at) FROM reviews", Integer.class);
	}

	private long countQueries() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		list("status=PENDING&size=50").andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

}
