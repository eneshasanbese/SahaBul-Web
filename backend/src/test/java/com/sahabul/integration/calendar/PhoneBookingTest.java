package com.sahabul.integration.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.service.interfaces.ISlotService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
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
import org.springframework.transaction.IllegalTransactionStateException;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PhoneBookingTest {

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
	private SlotClosureRepository slotClosureRepository;

	@Autowired
	private ISlotService slotService;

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

	// Kaydetme

	@Test
	@DisplayName("Telefon rezervasyonu hemen kesinleşir; fiyatı ve girenin adı yazılır (FR-30)")
	void savesPhoneBooking() throws Exception {
		ResultActions response = send(slot(tuesday, 20), "  Örnek Müşteri ", "+905550000009");

		Booking booking = bookingRepository.findAll().getFirst();
		response.andExpect(status().isCreated())
				.andExpect(content().json("{\"id\": " + booking.getId() + "}", JsonCompareMode.STRICT));
		assertThat(booking.getPitch().getId()).isEqualTo(pitch.getId());
		assertThat(booking.getSource()).isEqualTo(BookingSource.PHONE);
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(booking.getStartsAt()).isEqualTo(slot(tuesday, 20));
		assertThat(booking.getPrice()).isEqualByComparingTo("1500");
		assertThat(booking.getCustomerName()).isEqualTo("Örnek Müşteri");
		assertThat(booking.getCustomerPhone()).isEqualTo("+905550000009");
		assertThat(booking.getCreatedByUser().getId()).isEqualTo(business.getOwner().getId());
		assertThat(booking.getCreatedByName()).isEqualTo(business.getOwner().getFullName());
	}

	@Test
	@DisplayName("Sonraki fiyat değişikliği kaydedilmiş rezervasyonu değiştirmez (FR-19)")
	void keepsPrice() throws Exception {
		book(slot(tuesday, 20));

		mvc.perform(put("/api/business/pitches/" + pitch.getId() + "/prices")
				.header("Authorization", owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"weekdayDay": 950, "weekdayEvening": 1700, "weekendDay": 1300, "weekendEvening": 1900,
						 "eveningStartHour": 18}""")).andExpect(status().isOk());

		assertThat(bookingRepository.findAll().getFirst().getPrice()).isEqualByComparingTo("1500");
	}

	@Test
	@DisplayName("Gece yarısından sonraki saat, başladığı çalışma gününün akşam fiyatıyla kaydedilir (FR-18)")
	void usesPriceOfWorkingDay() throws Exception {
		openEveryDay(16, 2);

		// Cumartesi 01:00, cuma akşamının saatidir
		book(slot(monday.plusDays(5), 1)).andExpect(status().isCreated());

		assertThat(bookingRepository.findAll().getFirst().getPrice()).isEqualByComparingTo("1500");
	}

	@Test
	@DisplayName("Aynı müşteri numarasıyla birden çok rezervasyon girilir (FR-30)")
	void acceptsSamePhoneTwice() throws Exception {
		send(slot(tuesday, 20), "Örnek Müşteri", "+905550000009").andExpect(status().isCreated());
		send(slot(tuesday, 21), "Örnek Müşteri", "+905550000009").andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Telefon rezervasyonu kimseye bildirim göndermez (FR-56)")
	void sendsNoNotification() throws Exception {
		testBusinesses.hire(business);

		book(slot(tuesday, 20)).andExpect(status().isCreated());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Zorunlu alanlar kendi yazılarıyla reddedilir (FR-30)")
	void rejectsInvalidFields() throws Exception {
		sendBody("""
				{"startsAt": null, "customerName": "  ", "customerPhone": "+902161234567"}""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(3)))
				.andExpect(content().json("""
						{"fieldErrors": [
						  {"field": "startsAt", "message": "Bir saat seç."},
						  {"field": "customerName", "message": "Müşterinin adını yaz."},
						  {"field": "customerPhone", "message": "Cep telefonu 5 ile başlar ve 10 hanedir."}
						]}"""));
	}

	@Test
	@DisplayName("Müşterinin adı en çok 100 karakterdir (FR-30)")
	void limitsCustomerName() throws Exception {
		send(slot(tuesday, 20), "x".repeat(101), "+905550000009").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].message")
						.value("Müşterinin adı en çok 100 karakter olabilir."));
		send(slot(tuesday, 20), "x".repeat(100), "+905550000009").andExpect(status().isCreated());
	}

	// Alınamayan saatler

	@Test
	@DisplayName("Rezervasyonlu, ayrılmış ve kapalı saat doludur (FR-27)")
	void rejectsTakenSlot() throws Exception {
		testBusinesses.addBooking(pitch, slot(tuesday, 18));
		testBusinesses.addHold(pitch, slot(tuesday, 19), clock.instant().plusSeconds(200));
		testBusinesses.addClosure(pitch, slot(tuesday, 20));

		for (int hour = 18; hour <= 20; hour++) {
			book(slot(tuesday, hour)).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("SLOT_TAKEN"))
					.andExpect(jsonPath("$.detail").value("Bu saat az önce doldu. Başka bir saat seç."));
		}
		assertThat(bookingRepository.count()).isEqualTo(2);
	}

	@Test
	@DisplayName("Süresi dolmuş ayırmanın ve başka sahanın dolu saati alınır (FR-28)")
	void acceptsFreeSlot() throws Exception {
		Pitch otherPitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addBooking(otherPitch, slot(tuesday, 18));
		testBusinesses.addClosure(otherPitch, slot(tuesday, 19));
		testBusinesses.addHold(pitch, slot(tuesday, 20), clock.instant().minusSeconds(1));

		for (int hour = 18; hour <= 20; hour++) {
			book(slot(tuesday, hour)).andExpect(status().isCreated());
		}
	}

	@Test
	@DisplayName("Başlamış saat, yarım saat ve çalışma saatinin dışı seçilemez (FR-25, FR-26)")
	void rejectsUnbookableSlot() throws Exception {
		assertNotBookable(slot(monday, 12));
		assertNotBookable(slot(tuesday, 20).plusSeconds(1800));
		assertNotBookable(slot(tuesday, 9));
		assertThat(bookingRepository.count()).isZero();
	}

	@Test
	@DisplayName("14. günün son saati alınır, 15. günün ilk saati alınmaz (FR-26)")
	void limitsDays() throws Exception {
		openEveryDay(0, 0);

		book(slot(monday.plusDays(14), 23)).andExpect(status().isCreated());
		assertNotBookable(slot(monday.plusDays(15), 0));
	}

	@Test
	@DisplayName("Yayında olmayan sahaya telefon rezervasyonu girilemez (FR-30)")
	void needsPublishedPitch() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");

		book(slot(tuesday, 20)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PITCH_NOT_PUBLISHED"));
	}

	@Test
	@DisplayName("Fiyatı eksik sahaya telefon rezervasyonu girilemez (FR-30)")
	void needsPrices() throws Exception {
		jdbc.update("UPDATE pitches SET weekend_day_price = NULL");

		book(slot(tuesday, 20)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PRICES_MISSING"));
	}

	@Test
	@DisplayName("Saat kontrolü, kilidi tutacak açık bir transaction ister (FR-27)")
	void slotCheckNeedsTransaction() {
		assertThatThrownBy(() -> slotService.lockBookable(pitch.getId(), slot(tuesday, 20)))
				.isInstanceOf(IllegalTransactionStateException.class);
	}

	// Aynı anda gelen istekler

	@Test
	@DisplayName("Aynı saate aynı anda gelen 8 istekten yalnız biri alır, diğerlerine dolduğu bildirilir (FR-27)")
	void savesOnlyOneOfSimultaneousBookings() throws Exception {
		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> resultOf(book(slot(tuesday, 20)))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("201");
		assertThat(results).filteredOn("409 SLOT_TAKEN"::equals).hasSize(7);
	}

	@Test
	@DisplayName("Aynı saate aynı anda gelen kapatma ve rezervasyondan yalnız biri olur (FR-20, FR-27)")
	void savesClosureOrBooking() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			// Hangisinin önce işleneceği belli değildir; on ayrı saatte denenir
			for (int hour = 10; hour < 20; hour++) {
				Instant startsAt = slot(tuesday, hour);
				Future<String> booking = executor.submit(() -> resultOf(book(startsAt)));
				Future<String> closure = executor.submit(() -> resultOf(close(startsAt)));

				List<String> results = List.of(booking.get(30, TimeUnit.SECONDS), closure.get(30, TimeUnit.SECONDS));

				assertThat(results).isIn(List.of("201", "409 PITCH_HAS_BOOKINGS"), List.of("409 SLOT_TAKEN", "204"));
			}
		}
		assertThat(bookingRepository.count() + slotClosureRepository.count()).isEqualTo(10);
	}

	@Test
	@DisplayName("Aynı anda gelen yayından kaldırma ve rezervasyondan yalnız biri olur (FR-21, FR-30)")
	void savesUnpublicationOrBooking() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int i = 0; i < 10; i++) {
				pitch = testBusinesses.addPublishedPitch(business);
				Future<String> booking = executor.submit(() -> resultOf(book(slot(tuesday, 20))));
				Future<String> unpublication = executor.submit(() -> resultOf(unpublish()));

				List<String> results = List.of(booking.get(30, TimeUnit.SECONDS),
						unpublication.get(30, TimeUnit.SECONDS));

				assertThat(results).isIn(List.of("201", "409 PITCH_HAS_BOOKINGS"),
						List.of("422 PITCH_NOT_PUBLISHED", "200"));
			}
		}
		// Yayında olmayan hiçbir sahada rezervasyon kalmaz
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM bookings b JOIN pitches p ON p.id = b.pitch_id WHERE NOT p.is_published""",
				Integer.class)).isZero();
	}

	// Yardımcılar

	private ResultActions book(Instant startsAt) throws Exception {
		return send(startsAt, "Örnek Müşteri", "+905550000009");
	}

	private ResultActions send(Instant startsAt, String customerName, String customerPhone) throws Exception {
		return sendBody("""
				{"startsAt": "%s", "customerName": "%s", "customerPhone": "%s"}"""
				.formatted(startsAt, customerName, customerPhone));
	}

	private ResultActions sendBody(String body) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/phone-bookings")
				.header("Authorization", owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions close(Instant startsAt) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/closures")
				.header("Authorization", owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"startsAt\": \"" + startsAt + "\", \"hourCount\": 1}"));
	}

	private ResultActions unpublish() throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/unpublish")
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

	/** "201" veya hata kodu varsa "409 SLOT_TAKEN" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

	private void assertNotBookable(Instant startsAt) throws Exception {
		book(startsAt).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_NOT_BOOKABLE"))
				.andExpect(jsonPath("$.detail").value("Bu saat artık seçilemez. Başka bir saat seç."));
	}

}
