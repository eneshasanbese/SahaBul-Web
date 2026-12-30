package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class JoinRequestListTest {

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

	/** İsteklerine bakan oyuncu. */
	private User player;

	private String playerLogin;

	private LocalDate monday;

	/** Her test pazartesi 12:35'te başlar: 12:00 maçı sürüyor, 13:00 maçına 30 dakikadan az var. */
	@BeforeEach
	void savePitchAndPlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12).plusSeconds(35 * 60));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		playerLogin = testUsers.login(player);
	}

	@Test
	@DisplayName("Bekleyen istekler ile oynanacak ve süren maçlar üstte, yakından uzağa gelir (FR-73)")
	void listsActiveRequestsFirst() throws Exception {
		JoinRequest tomorrow = addRequest(slot(1, 20), JoinRequestStatus.PENDING);
		JoinRequest rejected = addRequest(slot(2, 20), JoinRequestStatus.REJECTED);
		JoinRequest tonight = addRequest(slot(0, 20), JoinRequestStatus.ACCEPTED);
		JoinRequest playing = addRequest(slot(0, 12), JoinRequestStatus.ACCEPTED);

		list("").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id",
						contains(idOf(playing), idOf(tonight), idOf(tomorrow), idOf(rejected))))
				.andExpect(jsonPath("$.items[*].status", contains("ACCEPTED", "ACCEPTED", "PENDING", "REJECTED")));
	}

	@Test
	@DisplayName("Sonuçlanan istekler ile oynanmış ve iptal edilmiş maçlar altta, yeniden eskiye gelir (FR-73)")
	void listsFinishedRequestsLast() throws Exception {
		JoinRequest played = addRequest(slot(-1, 20), JoinRequestStatus.ACCEPTED);
		JoinRequest expired = addRequest(slot(0, 13), JoinRequestStatus.PENDING);
		JoinRequest cancelled = addRequest(slot(1, 21), JoinRequestStatus.ACCEPTED);
		cancelBooking(cancelled);
		JoinRequest withdrawn = addRequest(slot(1, 22), JoinRequestStatus.WITHDRAWN);
		JoinRequest rejected = addRequest(slot(2, 20), JoinRequestStatus.REJECTED);
		JoinRequest tomorrow = addRequest(slot(1, 20), JoinRequestStatus.PENDING);

		list("").andExpect(jsonPath("$.items[*].id",
				contains(idOf(tomorrow), idOf(rejected), idOf(withdrawn), idOf(cancelled), idOf(expired), idOf(played))))
				.andExpect(jsonPath("$.items[*].status",
						contains("PENDING", "REJECTED", "WITHDRAWN", "ACCEPTED", "DROPPED", "ACCEPTED")))
				.andExpect(jsonPath("$.items[*].matchCancelled", contains(false, false, false, true, false, false)));
	}

	@Test
	@DisplayName("Kartta saha, maç ve seçilen satır yazar; ilan sahibinin adı ve telefonu yazmaz (FR-53, FR-73)")
	void showsCard() throws Exception {
		JoinRequest request = addRequest(slot(1, 20), JoinRequestStatus.ACCEPTED);

		// Tam karşılaştırma, listede başka alan olmadığını da denetler
		list("").andExpect(status().isOk()).andExpect(content().json("""
				{"items": [{"id": %d, "adId": %d, "status": "ACCEPTED", "matchCancelled": false,
				  "businessName": "Örnek Halı Saha", "pitchName": "A Sahası", "districtName": "%s", "startsAt": "%s",
				  "position": "FORWARD", "level": "ADVANCED"}],
				 "page": 0, "size": 20, "totalItems": 1, "hasNext": false}"""
				.formatted(request.getId(), request.getAd().getId(), business.getDistrict().getName(), slot(1, 20)),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Oyuncu yalnız kendi isteklerini görür; isteği yoksa liste boştur (FR-10, FR-73)")
	void hidesOtherRequests() throws Exception {
		AdPosition row = addRow(testBusinesses.addBooking(pitch, slot(1, 20)));
		testAds.addRequest(row, JoinRequestStatus.PENDING);

		list("").andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(0)))
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	@DisplayName("İstekler sayfalara tekrarsız dağılır (FR-73)")
	void splitsPages() throws Exception {
		// Aynı saatteki maçlarda sonra gönderilen istek üsttedir
		Pitch otherPitch = testBusinesses.addPublishedPitch(business, "B Sahası");
		JoinRequest first = addRequest(pitch, slot(1, 20), JoinRequestStatus.PENDING);
		JoinRequest second = addRequest(otherPitch, slot(1, 20), JoinRequestStatus.PENDING);
		JoinRequest rejected = addRequest(slot(1, 21), JoinRequestStatus.REJECTED);

		list("?size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(second), idOf(first))))
				.andExpect(jsonPath("$.totalItems").value(3))
				.andExpect(jsonPath("$.hasNext").value(true));
		list("?size=2&page=1").andExpect(jsonPath("$.items[*].id", contains(idOf(rejected))))
				.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("Geçersiz sayfa boyutu 400 alır")
	void rejectsInvalidPage() throws Exception {
		list("?size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// Sorgu sayısı

	@Test
	@DisplayName("İstek sayısı artınca listenin sorgu sayısı artmaz (FR-73)")
	void listUsesSameQueryCount() throws Exception {
		addRequestsAtNewBusinesses(3);
		// İlk istek oturumun son kullanım zamanını da yazar; sayıma girmez
		list("");

		long queriesForThree = countListQueries(3);
		addRequestsAtNewBusinesses(6);

		assertThat(countListQueries(9)).isEqualTo(queriesForThree);
	}

	@Test
	@DisplayName("İstek sayısı artınca ilan ayrıntısının sorgu sayısı artmaz (FR-52)")
	void detailUsesSameQueryCount() throws Exception {
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, slot(1, 20)));
		AdPosition row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 10);
		String ownerLogin = testUsers.login(ad.getBooking().getPlayer());
		addRequests(row, 3);
		detail(ad, ownerLogin);

		long queriesForThree = countDetailQueries(ad, ownerLogin, 3);
		addRequests(row, 6);

		assertThat(countDetailQueries(ad, ownerLogin, 9)).isEqualTo(queriesForThree);
	}

	// Yardımcılar

	private ResultActions list(String query) throws Exception {
		return mvc.perform(get("/api/join-requests" + query).header("Authorization", playerLogin));
	}

	private ResultActions detail(PlayerAd ad, String login) throws Exception {
		return mvc.perform(get("/api/ads/" + ad.getId()).header("Authorization", login));
	}

	/** Oyuncunun, başkasının ilanına gönderdiği istek. */
	private JoinRequest addRequest(Instant startsAt, JoinRequestStatus status) {
		return addRequest(pitch, startsAt, status);
	}

	private JoinRequest addRequest(Pitch pitch, Instant startsAt, JoinRequestStatus status) {
		return testAds.addRequest(addRow(testBusinesses.addBooking(pitch, startsAt)), player, status);
	}

	private AdPosition addRow(Booking booking) {
		return testAds.addPosition(testAds.add(booking), PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
	}

	/** Her istek başka işletmededir; işletme ayrı ayrı okunursa sorgu sayısı artar. */
	private void addRequestsAtNewBusinesses(int count) {
		for (int i = 0; i < count; i++) {
			Pitch otherPitch = testBusinesses.addPublishedPitch(testBusinesses.create());
			addRequest(otherPitch, slot(1, 20), JoinRequestStatus.PENDING);
		}
	}

	/** Yarısı bekleyen, yarısı kabul edilmiş istekler kaydedilir. */
	private void addRequests(AdPosition row, int count) {
		for (int i = 0; i < count; i++) {
			testAds.addRequest(row, i % 2 == 0 ? JoinRequestStatus.PENDING : JoinRequestStatus.ACCEPTED);
		}
	}

	private long countListQueries(int expectedItems) throws Exception {
		Statistics statistics = clearStatistics();
		list("").andExpect(jsonPath("$.items", hasSize(expectedItems)));
		return statistics.getPrepareStatementCount();
	}

	private long countDetailQueries(PlayerAd ad, String login, int expectedRequests) throws Exception {
		Statistics statistics = clearStatistics();
		detail(ad, login).andExpect(jsonPath("$.totalRequestCount").value(expectedRequests));
		return statistics.getPrepareStatementCount();
	}

	private Statistics clearStatistics() {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		return statistics;
	}

	private void cancelBooking(JoinRequest request) {
		Booking booking = request.getAd().getBooking();
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER' WHERE id = ?""",
				booking.getPlayer().getId(), booking.getId());
	}

	/** Pazartesiden verilen gün kadar sonraki günün saati. */
	private Instant slot(int daysAfterMonday, int hour) {
		return TurkeyTime.at(monday.plusDays(daysAfterMonday), hour);
	}

	/** jsonPath küçük sayıları Integer okur. */
	private Integer idOf(JoinRequest request) {
		return request.getId().intValue();
	}

}
