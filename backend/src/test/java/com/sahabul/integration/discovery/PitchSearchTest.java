package com.sahabul.integration.discovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.support.MutableClock;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PitchSearchTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private BusinessRepository businessRepository;

	@Autowired
	private DistrictRepository districtRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	private Long istanbul;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void setUp() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		istanbul = jdbc.queryForObject("SELECT id FROM provinces WHERE name = 'İstanbul'", Long.class);
	}

	// Kart

	@Test
	@DisplayName("Kartta işletme, saha, ilçe, puan ve en düşük ile en yüksek fiyat yazar (FR-22)")
	void showsCard() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(addBusiness("Merkez Halı Saha", "Kadıköy"));
		testBusinesses.addReview(pitch, 5);
		testBusinesses.addReview(pitch, 4);

		search("").andExpect(status().isOk()).andExpect(content().json("""
				{
				  "items": [{
				    "id": %d, "businessName": "Merkez Halı Saha", "name": "A Sahası", "districtName": "Kadıköy",
				    "coverPhotoId": null, "averageRating": 4.5, "reviewCount": 2, "lowestPrice": 900,
				    "highestPrice": 1800, "slotPrice": null, "visible": true
				  }],
				  "page": 0, "size": 20, "totalItems": 1, "hasNext": false
				}
				""".formatted(pitch.getId()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Kartta sahanın kapak fotoğrafı bulunur (FR-15)")
	void showsCover() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
		addPhoto(pitch, 2);
		Long coverId = addPhoto(pitch, 1);

		search("").andExpect(jsonPath("$.items[0].coverPhotoId").value(coverId));
	}

	// Sıra

	@Test
	@DisplayName("Yuvarlanmış puanı eşit sahalardan yorumu çok olan üsttedir; puansız saha sondadır (FR-22, FR-46)")
	void sortsByRating() throws Exception {
		Business business = testBusinesses.create();
		Pitch unrated = testBusinesses.addPublishedPitch(business);
		// 90 / 19 = 4,74 ve 94 / 20 = 4,70; ikisi de 4,7'dir
		Pitch nineteenReviews = testBusinesses.addPublishedPitch(business);
		addReviews(nineteenReviews, 14, 5);
		addReviews(nineteenReviews, 5, 4);
		Pitch twentyReviews = testBusinesses.addPublishedPitch(business);
		addReviews(twentyReviews, 14, 5);
		addReviews(twentyReviews, 6, 4);
		Pitch bestRated = testBusinesses.addPublishedPitch(business);
		addReviews(bestRated, 1, 5);

		assertFound(search(""), bestRated, twentyReviews, nineteenReviews, unrated);
	}

	@Test
	@DisplayName("Kaldırılmış yorum puana ve sayıya girmez (FR-63)")
	void ignoresRemovedReview() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
		addReviews(pitch, 1, 4);
		Review removedReview = testBusinesses.addReview(pitch, 1);
		jdbc.update("UPDATE reviews SET removed_at = now() WHERE id = ?", removedReview.getId());

		search("").andExpect(jsonPath("$.items[0].averageRating").value(4.0))
				.andExpect(jsonPath("$.items[0].reviewCount").value(1));
		assertFound(search("minRating=4"), pitch);
	}

	@Test
	@DisplayName("Puansız sahalar işletme adına, saha adına ve eklenmeye göre, Türk alfabesiyle sıralanır (FR-22)")
	void sortsByName() throws Exception {
		Business zirve = addBusiness("Zirve", "Kadıköy");
		Pitch zirvePitch = testBusinesses.addPublishedPitch(zirve);
		Pitch incePitch = testBusinesses.addPublishedPitch(addBusiness("İnce Saha", "Kadıköy"));
		Pitch irmakPitch = testBusinesses.addPublishedPitch(addBusiness("Irmak Saha", "Kadıköy"));
		Business cinar = addBusiness("Çınar Spor", "Kadıköy");
		Pitch cinarB = testBusinesses.addPublishedPitch(cinar, "B Sahası");
		Pitch firstCinarA = testBusinesses.addPublishedPitch(cinar, "A Sahası");
		Pitch secondCinarA = testBusinesses.addPublishedPitch(cinar, "A Sahası");

		assertFound(search(""), firstCinarA, secondCinarA, cinarB, irmakPitch, incePitch, zirvePitch);
	}

	// Ad araması

	@ParameterizedTest
	@ValueSource(strings = {"IRMAK", "ırmak", "  Irmak ", "mak s", "%50", "şampiyon"})
	@DisplayName("Ad, büyük-küçük harfe bakılmadan işletme ve saha adının her yerinde aranır (FR-22)")
	void findsByName(String text) throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(addBusiness("Irmak Saha", "Kadıköy"), "%50 ŞAMPİYON");
		testBusinesses.addPublishedPitch(addBusiness("Zirve", "Kadıköy"));

		assertFound(searchText(text), pitch);
	}

	@ParameterizedTest
	@ValueSource(strings = {"irmak", "_", "%60"})
	@DisplayName("Noktalı i noktasız ı'yı bulmaz; % ve _ düz karakterdir (FR-22)")
	void doesNotFindOtherNames(String text) throws Exception {
		testBusinesses.addPublishedPitch(addBusiness("Irmak Saha", "Kadıköy"), "%50 ŞAMPİYON");

		assertFound(searchText(text));
	}

	@Test
	@DisplayName("Yalnız boşluk yazılırsa ad araması yapılmaz (FR-22)")
	void ignoresBlankText() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(testBusinesses.create());

		assertFound(searchText("   "), pitch);
	}

	// Filtreler

	@Test
	@DisplayName("İl ve ilçe filtreleri birlikte uygulanır (FR-22)")
	void filtersByPlace() throws Exception {
		Pitch besiktas = testBusinesses.addPublishedPitch(addBusiness("A", "Beşiktaş"));
		Pitch kadikoy = testBusinesses.addPublishedPitch(addBusiness("B", "Kadıköy"));
		Pitch cankaya = testBusinesses.addPublishedPitch(addBusiness("C", "Çankaya"));
		Long cankayaId = cankaya.getBusiness().getDistrict().getId();

		assertFound(search("provinceId=" + istanbul), besiktas, kadikoy);
		assertFound(search("provinceId=" + istanbul + "&districtId=" + kadikoy.getBusiness().getDistrict().getId()),
				kadikoy);
		assertFound(search("districtId=" + cankayaId), cankaya);
		assertFound(search("provinceId=" + istanbul + "&districtId=" + cankayaId));
	}

	@Test
	@DisplayName("Puan filtresi yuvarlanmış ortalamaya bakar: 3,95 olan saha \"4 ve üstü\"nde çıkar (FR-22, FR-46)")
	void filtersByRating() throws Exception {
		Business business = testBusinesses.create();
		testBusinesses.addPublishedPitch(business);
		// 79 / 20 = 3,95
		Pitch roundedToFour = testBusinesses.addPublishedPitch(business);
		addReviews(roundedToFour, 19, 4);
		addReviews(roundedToFour, 1, 3);
		Pitch three = testBusinesses.addPublishedPitch(business);
		addReviews(three, 1, 3);

		assertFound(search("minRating=4"), roundedToFour);
		assertFound(search("minRating=3"), roundedToFour, three);
		assertFound(search("minRating=5"));
	}

	@Test
	@DisplayName("Saat seçilmediyse fiyat filtresi dört fiyatın en düşüğüne bakar; sınırlar dahildir (FR-22)")
	void filtersByLowestPrice() throws Exception {
		Business business = testBusinesses.create();
		// En düşük fiyat her sahada başka bir türdedir
		Pitch pitch500 = addPitchWithPrices(business, 500, 1500, 1200, 1800);
		Pitch pitch600 = addPitchWithPrices(business, 900, 600, 1200, 1800);
		Pitch pitch700 = addPitchWithPrices(business, 900, 1500, 700, 1800);
		Pitch pitch800 = addPitchWithPrices(business, 900, 1500, 1200, 800);

		assertFound(search("minPrice=600&maxPrice=700.00"), pitch600, pitch700);
		assertFound(search("maxPrice=599.99"), pitch500);
		assertFound(search("minPrice=700.01"), pitch800);
	}

	// Sayfalar

	@Test
	@DisplayName("İki sayfa bütün sahaları tekrarsız verir; saatli aramada da böyledir (FR-22)")
	void splitsPages() throws Exception {
		Business business = addBusiness("Merkez", "Kadıköy");
		Pitch first = testBusinesses.addPublishedPitch(business);
		Pitch second = testBusinesses.addPublishedPitch(business);
		Pitch third = testBusinesses.addPublishedPitch(business);

		for (String filter : List.of("size=2", slotFilter(tuesday, 20) + "&size=2")) {
			assertFound(search(filter), first, second)
					.andExpect(jsonPath("$.totalItems").value(3))
					.andExpect(jsonPath("$.hasNext").value(true));
			assertFound(search(filter + "&page=1"), third)
					.andExpect(jsonPath("$.totalItems").value(3))
					.andExpect(jsonPath("$.hasNext").value(false));
			// Son sayfadan sonrası boştur, toplam yine doğrudur
			assertFound(search(filter + "&page=5")).andExpect(jsonPath("$.totalItems").value(3));
		}
	}

	// Saatli arama

	@Test
	@DisplayName("15 günün her saatinde arama, saha sayfasının boş saatlerini aynı fiyatla verir (FR-18, FR-22)")
	void matchesSlotsOfPitchPage() throws Exception {
		Business business = addBusiness("Merkez", "Kadıköy");
		List<Pitch> pitches = List.of(addPitchWithHours(business, 10, 2), addPitchWithHours(business, 0, 0),
				addPitchWithHours(business, null, null), addPitchWithHours(business, 9, 17));
		for (Pitch pitch : pitches) {
			fillSomeSlots(pitch);
		}

		Set<String> slotsOnPitchPages = new TreeSet<>();
		Set<String> slotsInSearch = new TreeSet<>();
		for (int day = 0; day <= 14; day++) {
			LocalDate date = monday.plusDays(day);
			for (Pitch pitch : pitches) {
				String body = bodyOf(mvc.perform(get("/api/pitches/" + pitch.getId() + "/slots?date=" + date)));
				List<Map<String, Object>> freeSlots = JsonPath.read(body, "$.slots[?(@.available == true)]");
				for (Map<String, Object> slot : freeSlots) {
					slotsOnPitchPages.add(pitch.getId() + " " + slot.get("startsAt") + " " + slot.get("price"));
				}
			}
			for (int hour = 0; hour < 24; hour++) {
				List<Map<String, Object>> cards = JsonPath.read(bodyOf(search(slotFilter(date, hour))), "$.items");
				for (Map<String, Object> card : cards) {
					slotsInSearch.add(card.get("id") + " " + TurkeyTime.at(date, hour) + " " + card.get("slotPrice"));
				}
			}
		}

		assertThat(slotsInSearch).isEqualTo(slotsOnPitchPages).hasSizeGreaterThan(400);
	}

	@Test
	@DisplayName("Saatli aramada fiyat filtresi seçilen saatin fiyatına bakar (FR-22)")
	void filtersBySlotPrice() throws Exception {
		// Salı 20:00 hafta içi akşamıdır: 1500 TL. Sahanın en düşük fiyatı 900 TL'dir
		Pitch pitch = testBusinesses.addPublishedPitch(addBusiness("Merkez", "Kadıköy"));
		String evening = slotFilter(tuesday, 20);

		assertFound(search(evening + "&minPrice=1500&maxPrice=1500"), pitch)
				.andExpect(jsonPath("$.items[0].slotPrice").value(1500.0));
		assertFound(search(evening + "&maxPrice=1499"));
		assertFound(search(evening + "&minPrice=1501"));
	}

	@Test
	@DisplayName("Başlamış saatte ve 14. günden sonra saatli arama boş döner (FR-26)")
	void findsNothingOutsideBookableDays() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(addBusiness("Merkez", "Kadıköy"));

		assertFound(search(slotFilter(monday, 12)));
		assertFound(search(slotFilter(monday, 13)), pitch);
		assertFound(search(slotFilter(monday.plusDays(14), 20)), pitch);
		assertFound(search(slotFilter(monday.plusDays(15), 20)));
	}

	// Geçersiz istek ve sorgu sayısı

	@Test
	@DisplayName("Kurala uymayan arama 400 alır; okunamayan tarih geçersiz istektir (FR-22)")
	void rejectsInvalidQuery() throws Exception {
		search("minPrice=20&maxPrice=10").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[*].message",
						contains("En çok fiyat, en az fiyattan küçük olamaz.")));
		search("size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		search("date=yarin").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Sorgu sayısı 2 ve 7 sahada aynıdır; saatli aramada da böyledir")
	void usesSameQueryCount() throws Exception {
		addRatedPitches(2);
		long queries = countQueries("");
		long slotQueries = countQueries(slotFilter(tuesday, 20));

		addRatedPitches(5);

		assertThat(countQueries("")).isEqualTo(queries);
		assertThat(countQueries(slotFilter(tuesday, 20))).isEqualTo(slotQueries);
	}

	// Yardımcılar: arama

	private ResultActions search(String query) throws Exception {
		return mvc.perform(get("/api/pitches?" + query));
	}

	private ResultActions searchText(String text) throws Exception {
		return mvc.perform(get("/api/pitches").param("search", text));
	}

	private String slotFilter(LocalDate date, int hour) {
		return "provinceId=" + istanbul + "&date=" + date + "&hour=" + hour;
	}

	/** Yalnız verilen sahalar, verilen sırayla bulunur. */
	private ResultActions assertFound(ResultActions response, Pitch... pitches) throws Exception {
		List<Integer> ids = JsonPath.read(bodyOf(response), "$.items[*].id");
		List<Integer> expectedIds = new ArrayList<>();
		for (Pitch pitch : pitches) {
			expectedIds.add(pitch.getId().intValue());
		}
		assertThat(ids).isEqualTo(expectedIds);
		return response;
	}

	private String bodyOf(ResultActions response) throws Exception {
		return response.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private long countQueries(String query) throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		search(query).andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

	// Yardımcılar: kayıtlar

	private Business addBusiness(String name, String districtName) {
		Long districtId = jdbc.queryForObject("SELECT id FROM districts WHERE name = ?", Long.class, districtName);
		Business business = testBusinesses.create();
		business.setName(name);
		business.setDistrict(districtRepository.findById(districtId).orElseThrow());
		businessRepository.save(business);
		return business;
	}

	private Pitch addPitchWithPrices(Business business, int weekdayDay, int weekdayEvening, int weekendDay,
			int weekendEvening) {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		jdbc.update("""
				UPDATE pitches SET weekday_day_price = ?, weekday_evening_price = ?, weekend_day_price = ?,
					weekend_evening_price = ? WHERE id = ?""",
				weekdayDay, weekdayEvening, weekendDay, weekendEvening, pitch.getId());
		return pitch;
	}

	/** Saha her gün aynı saatlerde açıktır; saatler null ise hep kapalıdır. */
	private Pitch addPitchWithHours(Business business, Integer openHour, Integer closeHour) {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		jdbc.update("UPDATE pitch_working_hours SET open_hour = ?, close_hour = ? WHERE pitch_id = ?", openHour,
				closeHour, pitch.getId());
		return pitch;
	}

	/** 15 günün her 5. saatine sırayla kapatma, rezervasyon, süren ayırma ve süresi dolmuş ayırma yazar. */
	private void fillSomeSlots(Pitch pitch) {
		for (int i = 0; i < 72; i++) {
			Instant startsAt = TurkeyTime.at(monday, 0).plus(Duration.ofHours(5 * i));
			switch (i % 4) {
				case 0 -> testBusinesses.addClosure(pitch, startsAt);
				case 1 -> testBusinesses.addBooking(pitch, startsAt);
				case 2 -> testBusinesses.addHold(pitch, startsAt, clock.instant().plus(Duration.ofHours(1)));
				default -> testBusinesses.addHold(pitch, startsAt, clock.instant().minusSeconds(1));
			}
		}
	}

	private void addReviews(Pitch pitch, int count, int rating) {
		for (int i = 0; i < count; i++) {
			testBusinesses.addReview(pitch, rating);
		}
	}

	/** Her saha başka işletmenindir; işletme ve sahip ayrı ayrı okunursa sorgu sayısı artar. */
	private void addRatedPitches(int count) {
		for (int i = 0; i < count; i++) {
			Business business = addBusiness("Merkez", "Kadıköy");
			testBusinesses.addReview(testBusinesses.addPublishedPitch(business), 5);
		}
	}

	private Long addPhoto(Pitch pitch, int sortOrder) {
		return jdbc.queryForObject("""
				INSERT INTO pitch_photos (pitch_id, image, thumbnail, sort_order)
				VALUES (?, 'x', 'x', ?) RETURNING id""", Long.class, pitch.getId(), sortOrder);
	}

}
