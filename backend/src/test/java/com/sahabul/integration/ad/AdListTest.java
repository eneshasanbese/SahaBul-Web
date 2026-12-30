package com.sahabul.integration.ad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class AdListTest {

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
	private BookingRepository bookingRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	/** Listelere bakan oyuncu. */
	private User player;

	private String playerLogin;

	private LocalDate monday;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void savePitchAndPlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(slot(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		playerLogin = testUsers.login(player);
	}

	// Arama

	@Test
	@DisplayName("Aramada başkalarının açık ilanları, maçı yakın olandan uzağa gelir (FR-50)")
	void listsOpenAds() throws Exception {
		PlayerAd tomorrow = addAd(slot(tuesday, 20));
		PlayerAd tonight = addAd(slot(monday, 20));
		PlayerAd full = addAd(slot(monday, 21));
		PlayerAd closed = addAd(slot(monday, 22));
		testAds.addWithForward(book(slot(monday, 23)));
		jdbc.update("UPDATE player_ads SET status = 'FULL' WHERE id = ?", full.getId());
		close(closed);

		assertFound("", tonight, tomorrow);
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kalan ilan aramadan çıkar (FR-55)")
	void hidesExpiredAds() throws Exception {
		PlayerAd ad = addAd(slot(monday, 20));

		clock.set(slot(monday, 20).minusSeconds(31 * 60));
		assertFound("", ad);
		clock.set(slot(monday, 20).minusSeconds(29 * 60));
		assertFound("");
	}

	@Test
	@DisplayName("Kartta sahanın bilgileri ve satırlar yazar, istek sayısı görünmez (FR-50)")
	void showsCard() throws Exception {
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, slot(monday, 20)));
		AdPosition row = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 2);
		testAds.addRequest(row, JoinRequestStatus.ACCEPTED);
		testAds.addRequest(row, JoinRequestStatus.PENDING);

		search("").andExpect(status().isOk()).andExpect(content().json("""
				{"items": [{"id": %d, "status": "OPEN", "businessName": "Örnek Halı Saha", "pitchName": "A Sahası",
				  "districtName": "%s", "startsAt": "%s", "pendingRequestCount": null, "positions": [
				    {"id": %d, "position": "FORWARD", "level": "ADVANCED", "neededCount": 2, "openCount": 1,
				     "feePerPerson": 150}]}],
				 "page": 0, "size": 20, "totalItems": 1, "hasNext": false}"""
				.formatted(ad.getId(), business.getDistrict().getName(), slot(monday, 20), row.getId()),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Aynı saatteki ilanlar sayfalara tekrarsız dağılır; sondan sonraki sayfa boştur (FR-50)")
	void splitsPages() throws Exception {
		PlayerAd first = addAd(slot(monday, 19));
		PlayerAd second = testAds.addWithForward(
				testBusinesses.addBooking(testBusinesses.addPublishedPitch(business, "B Sahası"), slot(monday, 20)));
		PlayerAd third = testAds.addWithForward(
				testBusinesses.addBooking(testBusinesses.addPublishedPitch(business, "C Sahası"), slot(monday, 20)));
		// İlk rezervasyon 20:00'ye sonradan geçer; veritabanı onu kendiliğinden sona koyar
		jdbc.update("UPDATE bookings SET starts_at = ? WHERE id = ?", Timestamp.from(slot(monday, 20)),
				first.getBooking().getId());

		search("?size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(first), idOf(second))))
				.andExpect(jsonPath("$.totalItems").value(3))
				.andExpect(jsonPath("$.hasNext").value(true));
		search("?size=2&page=1").andExpect(jsonPath("$.items[*].id", contains(idOf(third))))
				.andExpect(jsonPath("$.hasNext").value(false));
		search("?size=2&page=5").andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(0)))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Saha yayından kalksa veya sahibi askıya alınsa da ilan listede kalır (FR-50)")
	void keepsAdOfHiddenPitch() throws Exception {
		PlayerAd ad = addAd(slot(monday, 20));

		jdbc.update("UPDATE pitches SET is_published = false");
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", business.getOwner().getId());

		assertFound("", ad);
	}

	// Filtreler

	@Test
	@DisplayName("İlanlar ile ve ilçeye göre süzülür; başka ilin ilçesi boş liste verir (FR-50)")
	void filtersByPlace() throws Exception {
		List<Long> districts = jdbc.queryForList("SELECT min(id) FROM districts GROUP BY province_id ORDER BY 1 LIMIT 2",
				Long.class);
		long otherDistrictOfProvince = jdbc.queryForObject("""
				SELECT max(id) FROM districts WHERE province_id = (SELECT province_id FROM districts WHERE id = ?)""",
				Long.class, districts.get(0));
		PlayerAd first = addAdIn(districts.get(0));
		PlayerAd sameProvince = addAdIn(otherDistrictOfProvince);
		PlayerAd otherProvince = addAdIn(districts.get(1));

		assertFound("?provinceId=" + provinceOf(districts.get(0)), first, sameProvince);
		assertFound("?provinceId=" + provinceOf(districts.get(1)), otherProvince);
		assertFound("?provinceId=" + provinceOf(districts.get(0)) + "&districtId=" + districts.get(0), first);
		assertFound("?provinceId=" + provinceOf(districts.get(1)) + "&districtId=" + districts.get(0));
	}

	@Test
	@DisplayName("Gün, maçın Türkiye'deki günüdür: 00:00 yeni günün ilk, 23:00 son maçıdır (FR-50)")
	void filtersByDate() throws Exception {
		addAd(slot(monday, 23));
		PlayerAd first = addAd(slot(tuesday, 0));
		PlayerAd last = addAd(slot(tuesday, 23));
		addAd(slot(tuesday.plusDays(1), 0));

		assertFound("?date=" + tuesday, first, last);
	}

	@Test
	@DisplayName("Mevki süzülür; \"Fark etmez\" satırı her mevkiye uyar (FR-50)")
	void filtersByPosition() throws Exception {
		PlayerAd forward = addAd(slot(monday, 19), PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE);
		PlayerAd goalkeeper = addAd(slot(monday, 20), PlayerPosition.GOALKEEPER, PlayerLevel.INTERMEDIATE);
		PlayerAd any = addAd(slot(monday, 21), PlayerPosition.ANY, PlayerLevel.INTERMEDIATE);

		assertFound("?position=FORWARD", forward, any);
		assertFound("?position=GOALKEEPER", goalkeeper, any);
		assertFound("?position=DEFENDER", any);
	}

	@Test
	@DisplayName("Seviye süzülür (FR-50)")
	void filtersByLevel() throws Exception {
		PlayerAd beginner = addAd(slot(monday, 19), PlayerPosition.FORWARD, PlayerLevel.BEGINNER);
		PlayerAd advanced = addAd(slot(monday, 20), PlayerPosition.FORWARD, PlayerLevel.ADVANCED);

		assertFound("?level=BEGINNER", beginner);
		assertFound("?level=ADVANCED", advanced);
		assertFound("?level=INTERMEDIATE");
	}

	@Test
	@DisplayName("Mevki ve seviye aynı satırda aranır (FR-50)")
	void matchesPositionAndLevelInSameRow() throws Exception {
		PlayerAd ad = addAd(slot(monday, 20), PlayerPosition.GOALKEEPER, PlayerLevel.INTERMEDIATE);
		testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);

		assertFound("?position=FORWARD&level=ADVANCED", ad);
		assertFound("?position=GOALKEEPER&level=INTERMEDIATE", ad);
		assertFound("?position=FORWARD&level=INTERMEDIATE");
	}

	@Test
	@DisplayName("Bütün filtreler birlikte uygulanır (FR-50)")
	void appliesFiltersTogether() throws Exception {
		PlayerAd ad = addAd(slot(tuesday, 20), PlayerPosition.FORWARD, PlayerLevel.ADVANCED);
		addAd(slot(monday, 20), PlayerPosition.FORWARD, PlayerLevel.ADVANCED);
		addAd(slot(tuesday, 21), PlayerPosition.GOALKEEPER, PlayerLevel.ADVANCED);
		addAd(slot(tuesday, 22), PlayerPosition.FORWARD, PlayerLevel.BEGINNER);
		Long districtId = business.getDistrict().getId();

		assertFound("?provinceId=" + provinceOf(districtId) + "&districtId=" + districtId + "&date=" + tuesday
				+ "&position=FORWARD&level=ADVANCED", ad);
	}

	@Test
	@DisplayName("Dolan satır filtreye uymaz; ilan diğer satırıyla bulunur, dolu satır 0 yerle görünür (FR-50)")
	void ignoresFullRows() throws Exception {
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, slot(monday, 20)));
		AdPosition forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 2);
		testAds.addPosition(ad, PlayerPosition.GOALKEEPER, PlayerLevel.BEGINNER, 1);
		testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);
		testAds.addRequest(forward, JoinRequestStatus.PENDING);
		assertFound("?position=FORWARD", ad);

		testAds.addRequest(forward, JoinRequestStatus.ACCEPTED);

		assertFound("?position=FORWARD");
		assertFound("?level=ADVANCED");
		assertFound("?position=GOALKEEPER", ad);
		search("").andExpect(jsonPath("$.items[0].positions[*].openCount", contains(0, 1)));
	}

	@Test
	@DisplayName("Tanınmayan filtre değeri ve geçersiz sayfa 400 alır")
	void rejectsInvalidParameters() throws Exception {
		for (String query : List.of("?position=COACH", "?level=EXPERT", "?date=yarin", "?provinceId=abc")) {
			search(query).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
		}
		search("?size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		mine("?size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// İlanlarım

	@Test
	@DisplayName("İlanlarım'da önce süren ilanlar yakından uzağa, sonra kapananlar yeniden eskiye gelir (FR-73)")
	void listsOwnAds() throws Exception {
		PlayerAd played = testAds.addWithForward(book(slot(monday.minusDays(1), 20)));
		PlayerAd closedLater = testAds.addWithForward(book(slot(tuesday, 23)));
		close(closedLater);
		PlayerAd far = testAds.addWithForward(book(slot(tuesday, 20)));
		PlayerAd near = testAds.addWithForward(book(slot(monday, 20)));
		PlayerAd closedSooner = testAds.addWithForward(book(slot(monday, 23)));
		close(closedSooner);
		jdbc.update("UPDATE player_ads SET status = 'FULL' WHERE id = ?", near.getId());
		addAd(slot(monday, 21));

		mine("").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id",
						contains(idOf(near), idOf(far), idOf(closedLater), idOf(closedSooner), idOf(played))))
				.andExpect(jsonPath("$.items[*].status", contains("FULL", "OPEN", "CLOSED", "CLOSED", "CLOSED")))
				.andExpect(jsonPath("$.totalItems").value(5));
		mine("?size=2&page=1")
				.andExpect(jsonPath("$.items[*].id", contains(idOf(closedLater), idOf(closedSooner))))
				.andExpect(jsonPath("$.totalItems").value(5));
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kalan ilan İlanlarım'da kapananlara geçer (FR-55, FR-73)")
	void movesExpiredAdToClosed() throws Exception {
		PlayerAd expiring = testAds.addWithForward(book(slot(monday, 20)));
		PlayerAd later = testAds.addWithForward(book(slot(tuesday, 20)));

		clock.set(slot(monday, 20).minusSeconds(29 * 60));

		mine("").andExpect(jsonPath("$.items[*].id", contains(idOf(later), idOf(expiring))))
				.andExpect(jsonPath("$.items[*].status", contains("OPEN", "CLOSED")));
	}

	@Test
	@DisplayName("İlanlarım'da cevap bekleyen istek sayısı yazar; kapanmış ilanda 0'dır (FR-73)")
	void countsPendingRequests() throws Exception {
		PlayerAd ad = testAds.add(book(slot(monday, 20)));
		AdPosition forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		AdPosition any = testAds.addPosition(ad, PlayerPosition.ANY, PlayerLevel.ADVANCED, 1);
		for (JoinRequestStatus status : JoinRequestStatus.values()) {
			testAds.addRequest(forward, status);
		}
		testAds.addRequest(any, JoinRequestStatus.PENDING);
		testAds.addWithForward(book(slot(tuesday, 20)));

		mine("").andExpect(jsonPath("$.items[*].pendingRequestCount", contains(2, 0)));
		jdbc.update("UPDATE player_ads SET status = 'FULL' WHERE id = ?", ad.getId());
		mine("").andExpect(jsonPath("$.items[*].pendingRequestCount", contains(2, 0)));

		// Süresi geçen ilanın istekleri tabloda beklemede kalsa da sayılmaz
		clock.set(slot(monday, 20).minusSeconds(29 * 60));
		mine("").andExpect(jsonPath("$.items[*].pendingRequestCount", contains(0, 0)));
	}

	// Ayrıntı

	@Test
	@DisplayName("Başkası ilanı açanın adını görür, telefonunu ve e-postasını görmez (FR-53)")
	void showsDetailToOthers() throws Exception {
		PlayerAd ad = addAd(slot(monday, 20));
		User owner = ad.getBooking().getPlayer();

		ResultActions response = detail(ad).andExpect(status().isOk())
				.andExpect(jsonPath("$.own").value(false))
				.andExpect(jsonPath("$.ownerName").value(owner.getFullName()))
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.provinceName").isNotEmpty());

		assertThat(response.andReturn().getResponse().getContentAsString())
				.doesNotContain(owner.getPhone())
				.doesNotContain(owner.getEmail());
	}

	@Test
	@DisplayName("Dolmuş ilan herkese, kapanmış ilan yalnız sahibine açılır; olmayan ilan 404 alır (FR-55)")
	void limitsDetailByStatus() throws Exception {
		PlayerAd ad = addAd(slot(monday, 20));
		jdbc.update("UPDATE player_ads SET status = 'FULL'");
		detail(ad).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FULL"));

		close(ad);
		detail(ad).andExpect(status().isNotFound());

		PlayerAd own = testAds.addWithForward(book(slot(monday, 21)));
		close(own);
		detail(own).andExpect(status().isOk())
				.andExpect(jsonPath("$.own").value(true))
				.andExpect(jsonPath("$.closeReason").value("OWNER"));
		mvc.perform(get("/api/ads/0").header("Authorization", playerLogin)).andExpect(status().isNotFound());
	}

	// Sorgu sayısı

	@Test
	@DisplayName("İlan sayısı artınca arama, ilanlarım ve rezervasyon listesinin sorgu sayısı artmaz (FR-50)")
	void usesSameQueryCount() throws Exception {
		for (String address : List.of("/api/ads", "/api/ads/mine", "/api/bookings")) {
			jdbc.execute("TRUNCATE player_ads, bookings CASCADE");
			boolean own = !address.equals("/api/ads");
			addAdsAtNewBusinesses(3, own);
			// İlk istek oturumun son kullanım zamanını da yazar; sayıma girmez
			list(address);

			long queriesForThree = countQueries(address, 3);
			addAdsAtNewBusinesses(6, own);

			assertThat(countQueries(address, 9)).as(address).isEqualTo(queriesForThree);
		}
	}

	// Yardımcılar

	private ResultActions search(String query) throws Exception {
		return list("/api/ads" + query);
	}

	private ResultActions mine(String query) throws Exception {
		return list("/api/ads/mine" + query);
	}

	private ResultActions list(String address) throws Exception {
		return mvc.perform(get(address).header("Authorization", playerLogin));
	}

	private ResultActions detail(PlayerAd ad) throws Exception {
		return list("/api/ads/" + ad.getId());
	}

	/** Aramanın yalnız verilen ilanları, verilen sırayla bulduğu denetlenir. */
	private void assertFound(String query, PlayerAd... ads) throws Exception {
		List<Integer> ids = new ArrayList<>();
		for (PlayerAd ad : ads) {
			ids.add(idOf(ad));
		}
		String body = search(query).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalItems").value(ads.length))
				.andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<List<Integer>>read(body, "$.items[*].id")).isEqualTo(ids);
	}

	/** Oyuncunun kendi rezervasyonu. */
	private Booking book(Instant startsAt) {
		return book(pitch, startsAt);
	}

	private Booking book(Pitch pitch, Instant startsAt) {
		Booking booking = testBusinesses.addBooking(pitch, startsAt);
		booking.setPlayer(player);
		return bookingRepository.save(booking);
	}

	/** Başka bir oyuncunun, bir forvet arayan ilanı. */
	private PlayerAd addAd(Instant startsAt) {
		return testAds.addWithForward(testBusinesses.addBooking(pitch, startsAt));
	}

	private PlayerAd addAd(Instant startsAt, PlayerPosition position, PlayerLevel level) {
		PlayerAd ad = testAds.add(testBusinesses.addBooking(pitch, startsAt));
		testAds.addPosition(ad, position, level, 1);
		return ad;
	}

	/** Verilen ilçedeki yeni bir işletmenin sahasındaki ilan. */
	private PlayerAd addAdIn(Long districtId) {
		Business otherBusiness = testBusinesses.create();
		jdbc.update("UPDATE businesses SET district_id = ? WHERE id = ?", districtId, otherBusiness.getId());
		return testAds.addWithForward(
				testBusinesses.addBooking(testBusinesses.addPublishedPitch(otherBusiness), slot(monday, 20)));
	}

	/** Her ilan başka işletmededir; işletme veya satırlar ayrı ayrı okunursa sorgu sayısı artar. */
	private void addAdsAtNewBusinesses(int count, boolean own) {
		for (int i = 0; i < count; i++) {
			Pitch otherPitch = testBusinesses.addPublishedPitch(testBusinesses.create());
			Booking booking = own ? book(otherPitch, slot(monday, 20))
					: testBusinesses.addBooking(otherPitch, slot(monday, 20));
			testAds.addWithForward(booking);
		}
	}

	private long countQueries(String address, int expectedItems) throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		list(address).andExpect(jsonPath("$.items", hasSize(expectedItems)));
		return statistics.getPrepareStatementCount();
	}

	private void close(PlayerAd ad) {
		jdbc.update("UPDATE player_ads SET status = 'CLOSED', close_reason = 'OWNER' WHERE id = ?", ad.getId());
	}

	private Long provinceOf(Long districtId) {
		return jdbc.queryForObject("SELECT province_id FROM districts WHERE id = ?", Long.class, districtId);
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	/** jsonPath küçük sayıları Integer okur. */
	private Integer idOf(PlayerAd ad) {
		return ad.getId().intValue();
	}

}
