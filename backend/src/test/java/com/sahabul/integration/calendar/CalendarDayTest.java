package com.sahabul.integration.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.BookingStatus;
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class CalendarDayTest {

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

	private String owner;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. Saha yayındadır ve her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		owner = testUsers.login(business.getOwner());
	}

	// Sahalar

	@Test
	@DisplayName("Takvimde işletmenin adı ve sahaları ekleniş sırasıyla gelir (FR-30)")
	void listsPitches() throws Exception {
		Pitch secondPitch = testBusinesses.addPitch(business, "1 Numaralı Saha");
		testBusinesses.addPitch(testBusinesses.create());

		mvc.perform(get("/api/business/calendar").header("Authorization", owner)).andExpect(status().isOk())
				.andExpect(content().json("""
						{
						  "businessName": "Örnek Halı Saha",
						  "ownerSuspended": false,
						  "pitches": [
						    {"id": %d, "name": "A Sahası"},
						    {"id": %d, "name": "1 Numaralı Saha"}
						  ]
						}
						""".formatted(pitch.getId(), secondPitch.getId()), JsonCompareMode.STRICT));
	}

	// Günün saatleri

	@Test
	@DisplayName("Her saat, türünün alanlarıyla ve saat sırasıyla gelir (FR-30)")
	void showsEverySlotType() throws Exception {
		openEveryDay(10, 15);
		// Saatler karışık sırayla kaydedilir
		Long closureId = testBusinesses.addClosure(pitch, slot(tuesday, 13)).getId();
		Instant holdExpiresAt = clock.instant().truncatedTo(ChronoUnit.SECONDS).plusSeconds(200);
		testBusinesses.addHold(pitch, slot(tuesday, 12), holdExpiresAt);
		Booking phoneBooking = testBusinesses.addPhoneBooking(pitch, slot(tuesday, 11));
		Booking appBooking = testBusinesses.addBooking(pitch, slot(tuesday, 10));

		day(tuesday).andExpect(status().isOk()).andExpect(content().json("""
				{
				  "date": "%s",
				  "today": "%s",
				  "published": true,
				  "hoursEntered": true,
				  "slots": [
				    {"startsAt": "%s", "started": false, "type": "APP", "bookingId": %d, "customerName": "%s",
				     "price": 1500, "holdExpiresAt": null, "closureId": null, "closedByName": null},
				    {"startsAt": "%s", "started": false, "type": "PHONE", "bookingId": %d,
				     "customerName": "Örnek Müşteri", "price": 1500, "holdExpiresAt": null, "closureId": null,
				     "closedByName": null},
				    {"startsAt": "%s", "started": false, "type": "HELD", "bookingId": null, "customerName": null,
				     "price": null, "holdExpiresAt": "%s", "closureId": null, "closedByName": null},
				    {"startsAt": "%s", "started": false, "type": "CLOSED", "bookingId": null, "customerName": null,
				     "price": null, "holdExpiresAt": null, "closureId": %d, "closedByName": "%s"},
				    {"startsAt": "%s", "started": false, "type": "FREE", "bookingId": null, "customerName": null,
				     "price": 900, "holdExpiresAt": null, "closureId": null, "closedByName": null}
				  ]
				}
				""".formatted(tuesday, monday,
				slot(tuesday, 10), appBooking.getId(), appBooking.getPlayer().getFullName(),
				slot(tuesday, 11), phoneBooking.getId(),
				slot(tuesday, 12), holdExpiresAt,
				slot(tuesday, 13), closureId, business.getOwner().getFullName(),
				slot(tuesday, 14)), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Süresi dolmuş ve kapanmış ayırmanın saati boştur; okumak kaydı değiştirmez (FR-28)")
	void showsExpiredHoldAsFree() throws Exception {
		openEveryDay(10, 12);
		Booking expiredHold = testBusinesses.addHold(pitch, slot(tuesday, 10), clock.instant().minusSeconds(1));
		Booking closedHold = testBusinesses.addHold(pitch, slot(tuesday, 11), clock.instant().plusSeconds(200));
		closedHold.setStatus(BookingStatus.EXPIRED);
		bookingRepository.save(closedHold);

		day(tuesday).andExpect(jsonPath("$.slots[*].type", contains("FREE", "FREE")));

		assertThat(bookingRepository.findById(expiredHold.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.HELD);
	}

	@Test
	@DisplayName("Gece yarısından sonraki saat gerçek gününde, önceki günün akşam fiyatıyla gelir (FR-18)")
	void showsNightOnRealDate() throws Exception {
		openEveryDay(17, 2);
		LocalDate saturday = monday.plusDays(5);

		// 00:00 ve 01:00 cuma akşamının, 17:00 cumartesi gündüzün, sonrası cumartesi akşamının fiyatıyladır
		day(saturday).andExpect(jsonPath("$.slots", hasSize(9)))
				.andExpect(jsonPath("$.slots[0].startsAt").value(slot(saturday, 0).toString()))
				.andExpect(jsonPath("$.slots[0].price").value(1500.0))
				.andExpect(jsonPath("$.slots[1].price").value(1500.0))
				.andExpect(jsonPath("$.slots[2].startsAt").value(slot(saturday, 17).toString()))
				.andExpect(jsonPath("$.slots[2].price").value(1200.0))
				.andExpect(jsonPath("$.slots[3].price").value(1800.0));
	}

	@Test
	@DisplayName("Fiyatı eksik sahada boş saatin fiyatı yoktur (FR-17)")
	void hidesMissingPrice() throws Exception {
		jdbc.update("UPDATE pitches SET weekend_evening_price = NULL, is_published = false");

		day(tuesday).andExpect(jsonPath("$.published").value(false))
				.andExpect(jsonPath("$.slots[0].type").value("FREE"))
				.andExpect(jsonPath("$.slots[0].price").value((Object) null));
	}

	@Test
	@DisplayName("Tarih gönderilmezse bugün gelir; başlamış saatler işaretlidir (FR-30)")
	void showsTodayByDefault() throws Exception {
		openEveryDay(10, 15);

		day(null).andExpect(jsonPath("$.date").value(monday.toString()))
				.andExpect(jsonPath("$.today").value(monday.toString()))
				.andExpect(jsonPath("$.slots[*].started", contains(true, true, true, false, false)));
	}

	@Test
	@DisplayName("Türkiye'de gece 01:00'de UTC'nin tarihi dün olsa da bugün, Türkiye'nin tarihidir (FR-26)")
	void usesTurkishDate() throws Exception {
		clock.set(TurkeyTime.at(monday, 1));

		day(null).andExpect(jsonPath("$.today").value(monday.toString()))
				.andExpect(jsonPath("$.date").value(monday.toString()));
	}

	@Test
	@DisplayName("Başka günün ve başka sahanın kayıtları görünmez (FR-30)")
	void separatesDaysAndPitches() throws Exception {
		openEveryDay(0, 0);
		Pitch otherPitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addBooking(otherPitch, slot(tuesday, 12));
		testBusinesses.addClosure(otherPitch, slot(tuesday, 13));
		// Günün ilk ve son saatleri, bir de iki yanındaki günlerin en yakın saatleri
		testBusinesses.addBooking(pitch, slot(monday, 23));
		testBusinesses.addBooking(pitch, slot(tuesday, 0));
		testBusinesses.addClosure(pitch, slot(tuesday, 23));
		testBusinesses.addBooking(pitch, slot(tuesday.plusDays(1), 0));

		day(tuesday).andExpect(jsonPath("$.slots", hasSize(24)))
				.andExpect(jsonPath("$.slots[0].type").value("APP"))
				.andExpect(jsonPath("$.slots[23].type").value("CLOSED"))
				.andExpect(jsonPath("$.slots[?(@.type == 'FREE')]", hasSize(22)));
	}

	// Kapalı gün ve değişen saatler

	@Test
	@DisplayName("Saati girilmemiş sahada saat yoktur ve bu ayrıca bildirilir (FR-16)")
	void reportsMissingHours() throws Exception {
		jdbc.update("DELETE FROM pitch_working_hours");

		day(monday).andExpect(status().isOk()).andExpect(jsonPath("$.hoursEntered").value(false))
				.andExpect(jsonPath("$.slots", empty()));
	}

	@Test
	@DisplayName("Saatleri yarın başlayan saha bugün kapalıdır, ama saati girilmiş sayılır (FR-16)")
	void showsClosedDay() throws Exception {
		jdbc.update("UPDATE pitch_working_hours SET valid_from = ?", tuesday);

		day(monday).andExpect(jsonPath("$.hoursEntered").value(true)).andExpect(jsonPath("$.slots", empty()));
		day(tuesday).andExpect(jsonPath("$.slots", hasSize(14)));
	}

	@Test
	@DisplayName("Saatler bugün değiştiyse, dışarıda kalan başlamış rezervasyon listede kalır (FR-16)")
	void keepsBookingOutsideHours() throws Exception {
		Booking booking = testBusinesses.addBooking(pitch, slot(monday, 11));
		openEveryDay(22, 0);

		day(monday).andExpect(jsonPath("$.slots[*].type", contains("APP", "FREE", "FREE")))
				.andExpect(jsonPath("$.slots[0].bookingId").value(booking.getId()))
				.andExpect(jsonPath("$.slots[0].started").value(true));
	}

	@Test
	@DisplayName("Çalışma saatlerinin dışında kalan kapalı saat görünmez (FR-20)")
	void hidesClosureOutsideHours() throws Exception {
		testBusinesses.addClosure(pitch, slot(tuesday, 11));
		openEveryDay(22, 0);

		day(tuesday).andExpect(jsonPath("$.slots[*].type", contains("FREE", "FREE")));
	}

	// Sınırlar

	@Test
	@DisplayName("Takvim 30 gün öncesinden 14 gün sonrasına kadar açılır (FR-26, FR-30)")
	void limitsDates() throws Exception {
		day(monday.minusDays(30)).andExpect(status().isOk());
		day(monday.plusDays(14)).andExpect(status().isOk());

		assertOutOfRange(monday.minusDays(31));
		assertOutOfRange(monday.plusDays(15));
	}

	@Test
	@DisplayName("Tarih olmayan değer 400 alır")
	void rejectsInvalidDate() throws Exception {
		mvc.perform(get("/api/pitches/" + pitch.getId() + "/calendar?date=yarin").header("Authorization", owner))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Dolu günün sorgu sayısı boş gününkiyle aynıdır")
	void usesSameQueryCount() throws Exception {
		for (int hour = 10; hour < 15; hour++) {
			testBusinesses.addBooking(pitch, slot(tuesday, hour));
			testBusinesses.addClosure(pitch, slot(tuesday, hour + 5));
		}
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		// Oturumun son kullanımı yalnız ilk istekte yazılır; sayıları etkilemesin
		day(tuesday);

		statistics.clear();
		day(tuesday).andExpect(jsonPath("$.slots[?(@.type == 'APP')]", hasSize(5)));
		long queriesForFullDay = statistics.getPrepareStatementCount();
		statistics.clear();
		day(tuesday.plusDays(1)).andExpect(jsonPath("$.slots[?(@.type == 'FREE')]", hasSize(14)));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForFullDay);
	}

	// Yardımcılar

	/** Tarih null ise istekte gönderilmez. */
	private ResultActions day(LocalDate date) throws Exception {
		String query = date == null ? "" : "?date=" + date;
		return mvc.perform(get("/api/pitches/" + pitch.getId() + "/calendar" + query)
				.header("Authorization", owner));
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	/** Sahanın bütün günlerinin saatlerini değiştirir. */
	private void openEveryDay(int openHour, int closeHour) {
		jdbc.update("UPDATE pitch_working_hours SET open_hour = ?, close_hour = ? WHERE pitch_id = ?", openHour,
				closeHour, pitch.getId());
	}

	private void assertOutOfRange(LocalDate date) throws Exception {
		day(date).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DATE_OUT_OF_RANGE"));
	}

}
