package com.sahabul.integration.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.SlotClosure;
import com.sahabul.entity.User;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ClosureTest {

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
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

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

	// Kapatma

	@Test
	@DisplayName("Art arda üç saat tek seferde kapanır; kapatanın adı yazılır (FR-20)")
	void closesSlots() throws Exception {
		close(slot(tuesday, 20), 3).andExpect(status().isNoContent());

		List<SlotClosure> closures = slotClosureRepository.findAll();
		assertThat(closures).extracting(SlotClosure::getStartsAt)
				.containsExactly(slot(tuesday, 20), slot(tuesday, 21), slot(tuesday, 22));
		assertThat(closures).extracting(closure -> closure.getClosedByUser().getId())
				.containsOnly(business.getOwner().getId());
		assertThat(closures).extracting(SlotClosure::getClosedByName)
				.containsOnly(business.getOwner().getFullName());
	}

	@Test
	@DisplayName("Saatlerden ikisi rezervasyonla çakışırsa ikisi listelenir, hiçbir saat kapanmaz (FR-20, FR-21)")
	void rejectsBookedSlots() throws Exception {
		Booking hold = testBusinesses.addHold(pitch, slot(tuesday, 22), clock.instant().plusSeconds(200));
		Booking booking = testBusinesses.addBooking(pitch, slot(tuesday, 20));

		close(slot(tuesday, 19), 4).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PITCH_HAS_BOOKINGS"))
				.andExpect(jsonPath("$.conflicts[*].bookingId",
						contains(booking.getId().intValue(), hold.getId().intValue())))
				.andExpect(jsonPath("$.conflicts[1].status").value("HELD"));

		assertThat(slotClosureRepository.count()).isZero();
	}

	@Test
	@DisplayName("Aralığın dışındaki rezervasyon ve süresi dolmuş ayırma kapatmayı engellemez (FR-21)")
	void ignoresOtherBookings() throws Exception {
		testBusinesses.addBooking(pitch, slot(tuesday, 18));
		testBusinesses.addBooking(pitch, slot(tuesday, 21));
		testBusinesses.addHold(pitch, slot(tuesday, 20), clock.instant().minusSeconds(1));

		close(slot(tuesday, 19), 2).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Aralıkta zaten kapalı saat varsa kapatanı değişmez, diğerleri kapanır (FR-20)")
	void keepsClosedSlot() throws Exception {
		SlotClosure oldClosure = testBusinesses.addClosure(pitch, slot(tuesday, 20));
		User employee = testBusinesses.hire(business);
		owner = testUsers.login(employee);

		close(slot(tuesday, 19), 3).andExpect(status().isNoContent());

		assertThat(slotClosureRepository.count()).isEqualTo(3);
		assertThat(slotClosureRepository.findById(oldClosure.getId()).orElseThrow().getClosedByName())
				.isEqualTo(business.getOwner().getFullName());
		assertThat(slotClosureRepository.findAll()).extracting(SlotClosure::getClosedByName)
				.containsExactly(business.getOwner().getFullName(), employee.getFullName(), employee.getFullName());
	}

	@Test
	@DisplayName("Zaten kapalı saati yeniden kapatmak hata vermez ve ikinci kayıt açmaz (FR-20)")
	void acceptsClosingTwice() throws Exception {
		close(slot(tuesday, 20), 1).andExpect(status().isNoContent());
		close(slot(tuesday, 20), 1).andExpect(status().isNoContent());

		assertThat(slotClosureRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Başlamış saat kapanmaz (FR-20)")
	void rejectsStartedSlot() throws Exception {
		// Saat 12:00'yi geçti; 13:00 henüz başlamadı
		assertNotBookable(close(slot(monday, 12), 2));
		close(slot(monday, 13), 1).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Çalışma saatinin dışına taşan aralık ve yarım saat kapanmaz (FR-20)")
	void rejectsSlotOutsideHours() throws Exception {
		assertNotBookable(close(slot(tuesday, 9), 2));
		assertNotBookable(close(slot(tuesday, 23), 2));
		assertNotBookable(close(slot(tuesday, 15).plusSeconds(1800), 1));
	}

	@Test
	@DisplayName("En ileri 14. günün saatleri kapanır (FR-20, FR-26)")
	void limitsDays() throws Exception {
		openEveryDay(0, 0);

		assertNotBookable(close(slot(monday.plusDays(14), 23), 2));
		close(slot(monday.plusDays(14), 23), 1).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Ertesi gün de açıksa gece yarısını geçen 24 saatlik aralık kapanır (FR-20)")
	void closesAcrossMidnight() throws Exception {
		openEveryDay(0, 0);

		close(slot(tuesday, 12), 24).andExpect(status().isNoContent());

		assertThat(slotClosureRepository.count()).isEqualTo(24);
	}

	@Test
	@DisplayName("Yayında olmayan sahanın saati de kapanır (FR-20)")
	void closesUnpublishedPitch() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");

		close(slot(tuesday, 20), 1).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Kapatma, o sırada yapılan rezervasyonu da görür (FR-21)")
	void seesSimultaneousBooking() throws Exception {
		Booking booking = testBusinesses.addBooking(pitch, slot(tuesday, 15));

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// Başka bir işlem sahayı kilitler; rezervasyonun 20:00'ye alınması yeni rezervasyon yerine geçer
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.queryForList("SELECT id FROM pitches WHERE id = ? FOR UPDATE", pitch.getId());
				jdbc.update("UPDATE bookings SET starts_at = starts_at + interval '5 hours'");
				Future<ResultActions> waitingRequest = executor.submit(() -> close(slot(tuesday, 20), 1));
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isConflict())
					.andExpect(jsonPath("$.conflicts[*].bookingId", contains(booking.getId().intValue())));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "25", "null"})
	@DisplayName("En az 1, en çok 24 saat kapatılır (FR-20)")
	void rejectsHourCount(String hourCount) throws Exception {
		sendClosure("{\"startsAt\": \"" + slot(tuesday, 20) + "\", \"hourCount\": " + hourCount + "}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("hourCount"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Bitiş saatini seç."));
	}

	@Test
	@DisplayName("Başlangıcı olmayan kapatma isteği 400 alır (FR-20)")
	void needsStart() throws Exception {
		sendClosure("""
				{"startsAt": null, "hourCount": 1}""").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("startsAt"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Başlangıç saatini seç."));
	}

	// Açma

	@Test
	@DisplayName("Açılan saat boş olur; ikinci açma isteği 404 alır (FR-20)")
	void reopensSlot() throws Exception {
		SlotClosure closure = testBusinesses.addClosure(pitch, slot(tuesday, 10));
		SlotClosure otherClosure = testBusinesses.addClosure(pitch, slot(tuesday, 11));

		reopen(pitch, closure).andExpect(status().isNoContent());

		assertThat(slotClosureRepository.findAll()).extracting(SlotClosure::getId)
				.containsExactly(otherClosure.getId());
		mvc.perform(get("/api/pitches/" + pitch.getId() + "/calendar?date=" + tuesday).header("Authorization", owner))
				.andExpect(jsonPath("$.slots[0].type").value("FREE"));
		reopen(pitch, closure).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Başlamış kapalı saat açılmaz (FR-20)")
	void rejectsReopeningStartedSlot() throws Exception {
		SlotClosure closure = testBusinesses.addClosure(pitch, slot(monday, 12));

		assertNotBookable(reopen(pitch, closure));

		assertThat(slotClosureRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Kapalı saat başka sahanın adresiyle açılmaz (FR-20)")
	void rejectsReopeningFromOtherPitch() throws Exception {
		SlotClosure closure = testBusinesses.addClosure(pitch, slot(tuesday, 20));
		Pitch otherPitch = testBusinesses.addPublishedPitch(business);

		reopen(otherPitch, closure).andExpect(status().isNotFound());

		assertThat(slotClosureRepository.count()).isEqualTo(1);
	}

	// Yardımcılar

	private ResultActions close(Instant startsAt, int hourCount) throws Exception {
		return sendClosure("{\"startsAt\": \"" + startsAt + "\", \"hourCount\": " + hourCount + "}");
	}

	private ResultActions sendClosure(String body) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/closures")
				.header("Authorization", owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions reopen(Pitch pitchInAddress, SlotClosure closure) throws Exception {
		return mvc.perform(delete("/api/business/pitches/" + pitchInAddress.getId() + "/closures/" + closure.getId())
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

	private void assertNotBookable(ResultActions response) throws Exception {
		response.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SLOT_NOT_BOOKABLE"));
	}

}
