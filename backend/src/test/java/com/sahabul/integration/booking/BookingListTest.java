package com.sahabul.integration.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class BookingListTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private User player;

	/** Oyuncunun oturumu; isteklerin Authorization başlığına yazılır. */
	private String playerLogin;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	/** Her test pazartesi 12:30'da başlar. */
	@BeforeEach
	void savePitchAndPlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(slot(monday, 12).plusSeconds(1800));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		playerLogin = testUsers.login(player);
	}

	// Sekmeler

	@Test
	@DisplayName("Gelecek sekmesinde süren ve gelecek maçlar yakından uzağa sıralanır (FR-31)")
	void listsUpcoming() throws Exception {
		Booking tomorrow = book(slot(monday.plusDays(1), 20));
		Booking tonight = book(slot(monday, 20));
		Booking running = book(slot(monday, 12));
		book(slot(monday, 11));

		list("?tab=UPCOMING").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(idOf(running), idOf(tonight), idOf(tomorrow))))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Geçmiş sekmesinde bitmiş maçlar yeniden eskiye sıralanır (FR-31)")
	void listsPast() throws Exception {
		Booking lastWeek = book(slot(monday.minusDays(7), 20));
		Booking thisMorning = book(slot(monday, 11));
		Booking yesterday = book(slot(monday.minusDays(1), 20));
		book(slot(monday, 12));

		list("?tab=PAST").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(idOf(thisMorning), idOf(yesterday), idOf(lastWeek))))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Maç, başlangıcından tam 1 saat sonra Gelecek'ten Geçmiş'e geçer (FR-31)")
	void movesFinishedMatch() throws Exception {
		Booking match = book(slot(monday, 12));

		clock.set(slot(monday, 13));

		list("?tab=UPCOMING").andExpect(jsonPath("$.items", hasSize(0)));
		list("?tab=PAST").andExpect(jsonPath("$.items[*].id", contains(idOf(match))));
	}

	@Test
	@DisplayName("İptal edilenler maç tarihine göre yeniden eskiye, iptal edenin rolüyle gelir (FR-31)")
	void listsCancelled() throws Exception {
		Booking yesterday = book(slot(monday.minusDays(1), 20));
		Booking tomorrow = book(slot(monday.plusDays(1), 20));
		Booking tonight = book(slot(monday, 20));
		book(slot(monday, 21));
		cancel(tomorrow, UserRole.PLAYER);
		cancel(yesterday, UserRole.ADMIN);
		cancel(tonight, UserRole.EMPLOYEE);

		list("?tab=CANCELLED").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(idOf(tomorrow), idOf(tonight), idOf(yesterday))))
				.andExpect(jsonPath("$.items[*].cancelledByRole", contains("PLAYER", "EMPLOYEE", "ADMIN")))
				.andExpect(jsonPath("$.totalItems").value(3));
		list("?tab=UPCOMING").andExpect(jsonPath("$.items", hasSize(1)));
		list("?tab=PAST").andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	@DisplayName("Ayrılmış, süresi dolmuş ve başkasının kayıtları hiçbir sekmede görünmez (FR-31)")
	void hidesOtherRecords() throws Exception {
		Booking held = book(slot(monday, 20));
		Booking expired = book(slot(monday, 21));
		Booking expiredInPast = book(slot(monday.minusDays(1), 21));
		jdbc.update("UPDATE bookings SET status = 'HELD' WHERE id = ?", held.getId());
		jdbc.update("UPDATE bookings SET status = 'EXPIRED' WHERE id IN (?, ?)", expired.getId(),
				expiredInPast.getId());
		testBusinesses.addBooking(pitch, slot(monday, 22));
		testBusinesses.addBooking(pitch, slot(monday.minusDays(1), 22));
		testBusinesses.addPhoneBooking(pitch, slot(monday, 23));
		cancel(testBusinesses.addBooking(pitch, slot(monday, 19)), UserRole.ADMIN);

		for (String tab : List.of("UPCOMING", "PAST", "CANCELLED")) {
			list("?tab=" + tab).andExpect(status().isOk())
					.andExpect(jsonPath("$.items", hasSize(0)))
					.andExpect(jsonPath("$.totalItems").value(0));
		}
	}

	// Kart

	@Test
	@DisplayName("Kartta saha, ilçe, saat ve tutar yazar; sekme seçilmezse Gelecek açılır (FR-31)")
	void showsCard() throws Exception {
		Booking booking = book(slot(monday, 20));

		list("").andExpect(status().isOk()).andExpect(content().json("""
				{"items": [{"id": %d, "businessName": "Örnek Halı Saha", "pitchName": "A Sahası",
				  "districtName": "%s", "startsAt": "%s", "price": 1500, "cancelledByRole": null,
				  "rating": null, "reviewable": false, "adStatus": null}],
				 "page": 0, "size": 20, "totalItems": 1, "hasNext": false}"""
				.formatted(booking.getId(), business.getDistrict().getName(), slot(monday, 20)),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Sahası sonradan yayından kalkan rezervasyon listede kalır (FR-31)")
	void keepsBookingOfHiddenPitch() throws Exception {
		book(slot(monday, 20));
		jdbc.update("UPDATE pitches SET is_published = false");

		list("").andExpect(jsonPath("$.items", hasSize(1)));
	}

	// Sayfa

	@Test
	@DisplayName("Aynı saatteki rezervasyonlar sayfalara tekrarsız ve eksiksiz dağılır (FR-31)")
	void splitsPages() throws Exception {
		Booking first = book(slot(monday, 19));
		Booking second = book(testBusinesses.addPublishedPitch(business, "B Sahası"), slot(monday, 20));
		Booking third = book(testBusinesses.addPublishedPitch(business, "C Sahası"), slot(monday, 20));
		// İlk rezervasyon 20:00'ye sonradan geçer; veritabanı onu kendiliğinden sona koyar
		jdbc.update("UPDATE bookings SET starts_at = ? WHERE id = ?", Timestamp.from(slot(monday, 20)),
				first.getId());

		list("?size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(first), idOf(second))))
				.andExpect(jsonPath("$.totalItems").value(3))
				.andExpect(jsonPath("$.hasNext").value(true));
		list("?size=2&page=1").andExpect(jsonPath("$.items[*].id", contains(idOf(third))))
				.andExpect(jsonPath("$.hasNext").value(false));

		clock.set(slot(monday, 22));
		list("?tab=PAST&size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(third), idOf(second))))
				.andExpect(jsonPath("$.totalItems").value(3));

		// Sondan başa iptal edilir; sıra iptal sırasından etkilenmemelidir
		for (Booking booking : List.of(third, second, first)) {
			cancel(booking, UserRole.PLAYER);
		}
		list("?tab=CANCELLED&size=2").andExpect(jsonPath("$.items[*].id", contains(idOf(third), idOf(second))))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Rezervasyon sayısı artınca sorgu sayısı artmaz (FR-31)")
	void usesSameQueryCount() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		bookAtNewBusinesses(3);
		// İlk istek oturumun son kullanım zamanını da yazar; sayıma girmez
		list("");

		statistics.clear();
		list("").andExpect(jsonPath("$.items", hasSize(3)));
		long queriesForThree = statistics.getPrepareStatementCount();
		bookAtNewBusinesses(6);
		statistics.clear();
		list("").andExpect(jsonPath("$.items", hasSize(9)));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForThree);
	}

	@Test
	@DisplayName("Tanınmayan sekme ve geçersiz sayfa 400 alır")
	void rejectsInvalidParameters() throws Exception {
		list("?tab=HELD").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
		list("?size=51").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// Yardımcılar

	private ResultActions list(String query) throws Exception {
		return mvc.perform(get("/api/bookings" + query).header("Authorization", playerLogin));
	}

	/** Oyuncunun kesinleşmiş rezervasyonu kaydedilir. */
	private Booking book(Instant startsAt) {
		return book(pitch, startsAt);
	}

	private Booking book(Pitch pitch, Instant startsAt) {
		Booking booking = testBusinesses.addBooking(pitch, startsAt);
		booking.setPlayer(player);
		return bookingRepository.save(booking);
	}

	/** Her saha başka işletmenindir; işletme veya ilçe ayrı ayrı okunursa sorgu sayısı artar. */
	private void bookAtNewBusinesses(int count) {
		for (int i = 0; i < count; i++) {
			book(testBusinesses.addPublishedPitch(testBusinesses.create()), slot(monday, 20));
		}
	}

	/** Rezervasyon, verilen roldeki yeni bir kişi tarafından iptal edilmiş olur. */
	private void cancel(Booking booking, UserRole role) {
		User user = testUsers.create(role);
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = ?, cancelled_by_role = ?, cancel_reason = ? WHERE id = ?""", user.getId(),
				user.getFullName(), role.name(), role == UserRole.PLAYER ? null : "Zemin bakımı", booking.getId());
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	/** jsonPath küçük sayıları Integer okur. */
	private Integer idOf(Booking booking) {
		return booking.getId().intValue();
	}

}
