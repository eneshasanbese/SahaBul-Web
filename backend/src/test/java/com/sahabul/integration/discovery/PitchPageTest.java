package com.sahabul.integration.discovery;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PitchPageTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. Saha her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	// Saha sayfası

	@Test
	@DisplayName("Fotoğrafsız ve yorumsuz sahanın sayfası girişsiz açılır; işletmenin telefonu dönmez (FR-09)")
	void showsPitch() throws Exception {
		page(null).andExpect(status().isOk()).andExpect(content().json("""
				{
				  "id": %d, "businessName": "Örnek Halı Saha", "name": "A Sahası", "description": null,
				  "covered": true, "playersPerSide": 7, "hasShower": false, "hasParking": false,
				  "address": "Örnek Mah. 1. Sok. No: 1", "districtName": "%s", "provinceName": "%s",
				  "prices": {"weekdayDay": 900, "weekdayEvening": 1500, "weekendDay": 1200, "weekendEvening": 1800,
				             "eveningStartHour": 18},
				  "photoIds": [], "averageRating": null, "reviewCount": 0, "favorite": false, "latestReviews": []
				}
				""".formatted(pitch.getId(), business.getDistrict().getName(), provinceName()),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Fotoğraflar sırasıyla, kapak başta gelir (FR-15)")
	void showsPhotosInOrder() throws Exception {
		Integer secondPhoto = addPhoto(2);
		Integer cover = addPhoto(1);

		page(null).andExpect(jsonPath("$.photoIds", contains(cover, secondPhoto)));
	}

	@Test
	@DisplayName("Sayfada ortalama, yorum sayısı ve yalnız en yeni iki yorum bulunur (FR-46)")
	void showsLatestReviews() throws Exception {
		testBusinesses.addReview(pitch, 5);
		Review second = testBusinesses.addReview(pitch, 4);
		Review third = testBusinesses.addReview(pitch, 4);

		// 13 / 3 = 4,33
		page(null).andExpect(jsonPath("$.averageRating").value(4.3))
				.andExpect(jsonPath("$.reviewCount").value(3))
				.andExpect(jsonPath("$.latestReviews[*].id",
						contains(third.getId().intValue(), second.getId().intValue())));
	}

	@Test
	@DisplayName("Favori işareti yalnız sahayı favorisine ekleyen oyuncuda doludur (FR-24)")
	void showsFavorite() throws Exception {
		String player = testUsers.login(testUsers.create(UserRole.PLAYER));
		String otherPlayer = testUsers.login(testUsers.create(UserRole.PLAYER));
		mvc.perform(put("/api/favorites/" + pitch.getId()).header("Authorization", player))
				.andExpect(status().isNoContent());

		page(player).andExpect(jsonPath("$.favorite").value(true));
		page(otherPlayer).andExpect(jsonPath("$.favorite").value(false));
		page(null).andExpect(jsonPath("$.favorite").value(false));
		page(testUsers.login(business.getOwner())).andExpect(jsonPath("$.favorite").value(false));
	}

	// Günün saatleri

	@Test
	@DisplayName("Rezervasyonlu, ayrılmış ve kapalı saat dolu, süresi dolmuş ayırma boştur; nedeni dönmez (FR-09)")
	void showsTakenSlots() throws Exception {
		openEveryDay(10, 16);
		testBusinesses.addBooking(pitch, TurkeyTime.at(tuesday, 10));
		testBusinesses.addPhoneBooking(pitch, TurkeyTime.at(tuesday, 11));
		testBusinesses.addHold(pitch, TurkeyTime.at(tuesday, 12), clock.instant().plusSeconds(200));
		testBusinesses.addClosure(pitch, TurkeyTime.at(tuesday, 13));
		testBusinesses.addHold(pitch, TurkeyTime.at(tuesday, 14), clock.instant().minusSeconds(1));

		slots(tuesday).andExpect(status().isOk()).andExpect(content().json("""
				{
				  "date": "%s", "today": "%s", "closed": false,
				  "slots": [
				    {"startsAt": "%s", "price": 900, "available": false},
				    {"startsAt": "%s", "price": 900, "available": false},
				    {"startsAt": "%s", "price": 900, "available": false},
				    {"startsAt": "%s", "price": 900, "available": false},
				    {"startsAt": "%s", "price": 900, "available": true},
				    {"startsAt": "%s", "price": 900, "available": true}
				  ]
				}
				""".formatted(tuesday, monday, TurkeyTime.at(tuesday, 10), TurkeyTime.at(tuesday, 11),
				TurkeyTime.at(tuesday, 12), TurkeyTime.at(tuesday, 13), TurkeyTime.at(tuesday, 14),
				TurkeyTime.at(tuesday, 15)), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Gece yarısından sonraki saat gerçek gününde, önceki günün akşam fiyatıyla gelir (FR-18)")
	void showsNightOnRealDate() throws Exception {
		openEveryDay(17, 1);

		// Cumartesi 00:00 cuma akşamının, 17:00 cumartesi gündüzün fiyatıyladır
		slots(monday.plusDays(5)).andExpect(jsonPath("$.slots[0].startsAt")
				.value(TurkeyTime.at(monday.plusDays(5), 0).toString()))
				.andExpect(jsonPath("$.slots[0].price").value(1500.0))
				.andExpect(jsonPath("$.slots[1].price").value(1200.0));
	}

	@Test
	@DisplayName("Tarih gönderilmezse bugün gelir, başlamış saatler gelmez (FR-26)")
	void hidesStartedSlots() throws Exception {
		openEveryDay(10, 15);

		// Saat 12:00'yi geçti
		slots(null).andExpect(jsonPath("$.date").value(monday.toString()))
				.andExpect(jsonPath("$.slots[*].startsAt", contains(TurkeyTime.at(monday, 13).toString(),
						TurkeyTime.at(monday, 14).toString())));
	}

	@Test
	@DisplayName("Kapalı gün ile saatleri bitmiş gün ayırt edilir (FR-09)")
	void distinguishesClosedDay() throws Exception {
		openEveryDay(10, 12);
		slots(monday).andExpect(jsonPath("$.closed").value(false)).andExpect(jsonPath("$.slots", empty()));

		jdbc.update("DELETE FROM pitch_working_hours");
		slots(monday).andExpect(jsonPath("$.closed").value(true)).andExpect(jsonPath("$.slots", empty()));
	}

	@Test
	@DisplayName("Saatler bugünden 14. güne kadar açılır (FR-26)")
	void limitsDates() throws Exception {
		slots(monday).andExpect(status().isOk());
		slots(monday.plusDays(14)).andExpect(status().isOk());

		assertOutOfRange(monday.minusDays(1));
		assertOutOfRange(monday.plusDays(15));
	}

	@Test
	@DisplayName("Tarih olmayan değer 400 alır")
	void rejectsInvalidDate() throws Exception {
		mvc.perform(get("/api/pitches/" + pitch.getId() + "/slots?date=yarin")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	// Yorumlar

	@Test
	@DisplayName("Yorum ve cevapları yazanın adıyla, işletmenin cevabı işletme adıyla gelir (FR-46)")
	void showsReview() throws Exception {
		Review review = testBusinesses.addReview(pitch, 5);
		User player = testUsers.create(UserRole.PLAYER);
		ReviewReply ownerReply = testBusinesses.addReply(review, business.getOwner(), "Teşekkür ederiz.");
		ReviewReply playerReply = testBusinesses.addReply(review, player, "Katılıyorum.");
		setCreatedAt("reviews", review.getId(), "2026-12-20T09:00:00Z");
		setCreatedAt("review_replies", ownerReply.getId(), "2026-12-21T08:00:00Z");
		setCreatedAt("review_replies", playerReply.getId(), "2026-12-22T08:00:00Z");

		reviews("").andExpect(status().isOk()).andExpect(content().json("""
				{
				  "businessName": "Örnek Halı Saha", "pitchName": "A Sahası", "averageRating": 5.0, "reviewCount": 1,
				  "reviews": {
				    "items": [{
				      "id": %d, "authorName": "%s", "createdAt": "2026-12-20T09:00:00Z", "rating": 5,
				      "comment": "Zemin çok iyi.", "complainable": false, "complained": false,
				      "replies": [
				        {"id": %d, "authorName": "Örnek Halı Saha", "businessReply": true,
				         "createdAt": "2026-12-21T08:00:00Z", "text": "Teşekkür ederiz.",
				         "complainable": false, "complained": false},
				        {"id": %d, "authorName": "%s", "businessReply": false,
				         "createdAt": "2026-12-22T08:00:00Z", "text": "Katılıyorum.",
				         "complainable": false, "complained": false}
				      ]
				    }],
				    "page": 0, "size": 20, "totalItems": 1, "hasNext": false
				  }
				}
				""".formatted(review.getId(), review.getBooking().getPlayer().getFullName(), ownerReply.getId(),
				playerReply.getId(), player.getFullName()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Yorumlar yeniden eskiye, cevaplar eskiden yeniye sıralanır (FR-46)")
	void sortsReviewsAndReplies() throws Exception {
		// Kayıt sırası bilerek tarih sırasının tersidir
		Review newReview = testBusinesses.addReview(pitch, 5);
		Review oldReview = testBusinesses.addReview(pitch, 5);
		setCreatedAt("reviews", newReview.getId(), "2026-12-20T09:00:00Z");
		setCreatedAt("reviews", oldReview.getId(), "2026-12-10T09:00:00Z");
		ReviewReply newReply = testBusinesses.addReply(newReview, business.getOwner(), "İkinci");
		ReviewReply oldReply = testBusinesses.addReply(newReview, business.getOwner(), "Birinci");
		setCreatedAt("review_replies", newReply.getId(), "2026-12-22T09:00:00Z");
		setCreatedAt("review_replies", oldReply.getId(), "2026-12-21T09:00:00Z");

		reviews("").andExpect(jsonPath("$.reviews.items[*].id",
				contains(newReview.getId().intValue(), oldReview.getId().intValue())))
				.andExpect(jsonPath("$.reviews.items[0].replies[*].text", contains("Birinci", "İkinci")));
	}

	@Test
	@DisplayName("Kaldırılan yorum, onun cevabı ve kaldırılan cevap görünmez (FR-63)")
	void hidesRemovedContent() throws Exception {
		Review removedReview = testBusinesses.addReview(pitch, 1);
		testBusinesses.addReply(removedReview, business.getOwner(), "Kalkan yorumun cevabı");
		jdbc.update("UPDATE reviews SET removed_at = now()");
		Review review = testBusinesses.addReview(pitch, 5);
		testBusinesses.addReply(review, business.getOwner(), "Kalkan cevap");
		jdbc.update("UPDATE review_replies SET removed_at = now() WHERE review_id = ?", review.getId());
		testBusinesses.addReply(review, business.getOwner(), "Duran cevap");

		reviews("").andExpect(jsonPath("$.reviewCount").value(1))
				.andExpect(jsonPath("$.averageRating").value(5.0))
				.andExpect(jsonPath("$.reviews.totalItems").value(1))
				.andExpect(jsonPath("$.reviews.items[*].id", contains(review.getId().intValue())))
				.andExpect(jsonPath("$.reviews.items[0].replies[*].text", contains("Duran cevap")));
	}

	@Test
	@DisplayName("Yorumlar sayfa sayfa gelir; başka sahanın yorumu ve kaldırılan yorum sayılmaz (FR-46)")
	void splitsReviewPages() throws Exception {
		testBusinesses.addReview(testBusinesses.addPublishedPitch(business), 1);
		Review removedReview = testBusinesses.addReview(pitch, 1);
		jdbc.update("UPDATE reviews SET removed_at = now() WHERE id = ?", removedReview.getId());
		Review oldest = testBusinesses.addReview(pitch, 5);
		testBusinesses.addReview(pitch, 5);
		testBusinesses.addReview(pitch, 5);

		reviews("?size=2").andExpect(jsonPath("$.reviews.items", hasSize(2)))
				.andExpect(jsonPath("$.reviews.totalItems").value(3))
				.andExpect(jsonPath("$.reviews.hasNext").value(true));
		reviews("?size=2&page=1").andExpect(jsonPath("$.reviews.items[*].id", contains(oldest.getId().intValue())))
				.andExpect(jsonPath("$.averageRating").value(5.0))
				.andExpect(jsonPath("$.reviews.hasNext").value(false));
		reviews("?size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// Yardımcılar

	/** Oturum null ise istek girişsizdir. */
	private ResultActions page(String authorization) throws Exception {
		String address = "/api/pitches/" + pitch.getId();
		if (authorization == null) {
			return mvc.perform(get(address));
		}
		return mvc.perform(get(address).header("Authorization", authorization));
	}

	/** Tarih null ise istekte gönderilmez. */
	private ResultActions slots(LocalDate date) throws Exception {
		String query = date == null ? "" : "?date=" + date;
		return mvc.perform(get("/api/pitches/" + pitch.getId() + "/slots" + query));
	}

	private ResultActions reviews(String query) throws Exception {
		return mvc.perform(get("/api/pitches/" + pitch.getId() + "/reviews" + query));
	}

	private void assertOutOfRange(LocalDate date) throws Exception {
		slots(date).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DATE_OUT_OF_RANGE"));
	}

	/** Sahanın bütün günlerinin saatlerini değiştirir. */
	private void openEveryDay(int openHour, int closeHour) {
		jdbc.update("UPDATE pitch_working_hours SET open_hour = ?, close_hour = ?", openHour, closeHour);
	}

	private void setCreatedAt(String table, Long id, String createdAt) {
		jdbc.update("UPDATE " + table + " SET created_at = ?::timestamptz WHERE id = ?", createdAt, id);
	}

	private Integer addPhoto(int sortOrder) {
		return jdbc.queryForObject("""
				INSERT INTO pitch_photos (pitch_id, image, thumbnail, sort_order)
				VALUES (?, 'x', 'x', ?) RETURNING id""", Integer.class, pitch.getId(), sortOrder);
	}

	private String provinceName() {
		return jdbc.queryForObject("""
				SELECT p.name FROM provinces p JOIN districts d ON d.province_id = p.id WHERE d.id = ?""",
				String.class, business.getDistrict().getId());
	}

}
