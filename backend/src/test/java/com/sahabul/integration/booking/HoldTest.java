package com.sahabul.integration.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class HoldTest {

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
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private User player;

	/** Oyuncunun oturumu; isteklerin Authorization başlığına yazılır. */
	private String playerLogin;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. Saha yayındadır ve her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitchAndPlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		playerLogin = testUsers.login(player);
	}

	// Ayırma

	@Test
	@DisplayName("Boş saat 5 dakikalığına, o saatin fiyatıyla ayrılır (FR-19, FR-28)")
	void holdsFreeSlot() throws Exception {
		ResultActions response = hold(slot(tuesday, 20));

		Booking booking = bookingRepository.findAll().getFirst();
		response.andExpect(status().isCreated()).andExpect(content().json("""
				{"id": %d, "businessName": "Örnek Halı Saha", "pitchName": "A Sahası", "districtName": "%s",
				 "startsAt": "%s", "price": 1500, "remainingSeconds": 300, "nonRefundable": false}"""
				.formatted(booking.getId(), business.getDistrict().getName(), slot(tuesday, 20)),
				JsonCompareMode.STRICT));
		assertThat(booking.getPitch().getId()).isEqualTo(pitch.getId());
		assertThat(booking.getPlayer().getId()).isEqualTo(player.getId());
		assertThat(booking.getSource()).isEqualTo(BookingSource.APP);
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.HELD);
		assertThat(booking.getStartsAt()).isEqualTo(slot(tuesday, 20));
		assertThat(booking.getPrice()).isEqualByComparingTo("1500");
		// Saat 12:00'de ayrıldı; test sürerken geçen birkaç saniye önemsizdir
		assertThat(booking.getHoldExpiresAt()).isBetween(slot(monday, 12).plusSeconds(300),
				slot(monday, 12).plusSeconds(330));
	}

	@Test
	@DisplayName("Sonraki fiyat değişikliği ayrılmış saatin fiyatını değiştirmez (FR-19)")
	void keepsPrice() throws Exception {
		hold(slot(tuesday, 20));

		jdbc.update("UPDATE pitches SET weekday_evening_price = 1700");

		assertThat(bookingRepository.findAll().getFirst().getPrice()).isEqualByComparingTo("1500");
	}

	@Test
	@DisplayName("Maça 3 saatten az kaldıysa cevap, iptal ve iade edilemeyeceğini bildirir (FR-29)")
	void tellsNonRefundable() throws Exception {
		clock.set(slot(monday, 12).plusSeconds(1));

		hold(slot(monday, 15)).andExpect(jsonPath("$.nonRefundable").value(true));
		hold(slot(monday, 16)).andExpect(jsonPath("$.nonRefundable").value(false));
	}

	@Test
	@DisplayName("Rezervasyonlu, başkasının ayırdığı ve kapalı saat ayrılamaz (FR-27)")
	void rejectsTakenSlot() throws Exception {
		testBusinesses.addPhoneBooking(pitch, slot(tuesday, 18));
		testBusinesses.addHold(pitch, slot(tuesday, 19), clock.instant().plusSeconds(200));
		testBusinesses.addClosure(pitch, slot(tuesday, 20));

		for (int hour = 18; hour <= 20; hour++) {
			hold(slot(tuesday, hour)).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("SLOT_TAKEN"))
					.andExpect(jsonPath("$.detail").value("Bu saat az önce doldu. Başka bir saat seç."));
		}
	}

	@Test
	@DisplayName("Süresi dolmuş ayırmanın saati başka oyuncuya ayrılır (FR-28)")
	void holdsSlotOfExpiredHold() throws Exception {
		Booking expiredHold = testBusinesses.addHold(pitch, slot(tuesday, 20), clock.instant().minusSeconds(1));

		hold(slot(tuesday, 20)).andExpect(status().isCreated());

		assertThat(statusOf(expiredHold.getId())).isEqualTo("EXPIRED");
	}

	@Test
	@DisplayName("Başlamış saat, yarım saat ve 15. gün ayrılamaz (FR-25, FR-26)")
	void rejectsUnbookableSlot() throws Exception {
		List<Instant> unbookableSlots = List.of(slot(monday, 12), slot(tuesday, 20).plusSeconds(1800),
				slot(monday.plusDays(15), 10));

		for (Instant startsAt : unbookableSlots) {
			hold(startsAt).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("SLOT_NOT_BOOKABLE"));
		}
		assertThat(bookingRepository.count()).isZero();
	}

	@Test
	@DisplayName("14. günün saati ayrılır (FR-26)")
	void holdsLastDay() throws Exception {
		hold(slot(monday.plusDays(14), 23)).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Olmayan ve yayında olmayan sahanın saati ayrılamaz (FR-15)")
	void rejectsHiddenPitch() throws Exception {
		Pitch hiddenPitch = testBusinesses.addPitch(business);

		hold(hiddenPitch, slot(tuesday, 20)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		send(playerLogin, "{\"pitchId\": 0, \"startsAt\": \"" + slot(tuesday, 20) + "\"}")
				.andExpect(status().isNotFound());
	}

	// Tek ayırma

	@Test
	@DisplayName("Başka saat seçilince eski ayırma boşalır, yenisi ayrılır (FR-28)")
	void replacesOldHold() throws Exception {
		long oldHold = holdId(slot(tuesday, 20));

		long newHold = holdId(slot(tuesday, 21));

		assertThat(statusOf(oldHold)).isEqualTo("EXPIRED");
		assertThat(statusOf(newHold)).isEqualTo("HELD");
	}

	@Test
	@DisplayName("Oyuncu kendi ayırdığı saati yeniden isterse süre baştan başlar (FR-28)")
	void restartsOwnHold() throws Exception {
		long oldHold = holdId(slot(tuesday, 20));
		clock.advance(Duration.ofMinutes(3));

		hold(slot(tuesday, 20)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.remainingSeconds").value(300));

		assertThat(statusOf(oldHold)).isEqualTo("EXPIRED");
	}

	@Test
	@DisplayName("Yeni saat doluysa eski ayırma yine boşalır (FR-28)")
	void releasesOldHoldWhenNewSlotIsTaken() throws Exception {
		testBusinesses.addBooking(pitch, slot(tuesday, 21));
		long oldHold = holdId(slot(tuesday, 20));

		hold(slot(tuesday, 21)).andExpect(status().isConflict());

		assertThat(statusOf(oldHold)).isEqualTo("EXPIRED");
	}

	@Test
	@DisplayName("Yeni saatin sahası görünmüyorsa eski ayırma yine boşalır (FR-28)")
	void releasesOldHoldWhenPitchIsHidden() throws Exception {
		Pitch hiddenPitch = testBusinesses.addPitch(business);
		long oldHold = holdId(slot(tuesday, 20));

		hold(hiddenPitch, slot(tuesday, 21)).andExpect(status().isNotFound());

		assertThat(statusOf(oldHold)).isEqualTo("EXPIRED");
	}

	@Test
	@DisplayName("Yeni ayırma, oyuncunun kesinleşmiş rezervasyonuna ve başkasının ayırmasına dokunmaz (FR-28)")
	void keepsOtherBookings() throws Exception {
		long ownBooking = holdId(slot(tuesday, 18));
		jdbc.update("UPDATE bookings SET status = 'CONFIRMED'");
		Booking otherHold = testBusinesses.addHold(pitch, slot(tuesday, 19), clock.instant().plusSeconds(200));

		hold(slot(tuesday, 20)).andExpect(status().isCreated());

		assertThat(statusOf(ownBooking)).isEqualTo("CONFIRMED");
		assertThat(statusOf(otherHold.getId())).isEqualTo("HELD");
	}

	@Test
	@DisplayName("Sahası veya saati eksik istek 400 alır, eski ayırmaya dokunulmaz (FR-28)")
	void rejectsMissingFields() throws Exception {
		long oldHold = holdId(slot(tuesday, 20));

		send(playerLogin, "{}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(2)))
				.andExpect(content().json("""
						{"fieldErrors": [
						  {"field": "pitchId", "message": "Bir saha seç."},
						  {"field": "startsAt", "message": "Bir saat seç."}
						]}"""));

		assertThat(statusOf(oldHold)).isEqualTo("HELD");
	}

	// Bırakma

	@Test
	@DisplayName("Bırakılan saat hemen boşalır, ikinci bırakma hata vermez (FR-28)")
	void releasesHold() throws Exception {
		long hold = holdId(slot(tuesday, 20));

		release(hold).andExpect(status().isNoContent());
		release(hold).andExpect(status().isNoContent());

		assertThat(statusOf(hold)).isEqualTo("EXPIRED");
		String otherPlayer = testUsers.login(testUsers.create(UserRole.PLAYER));
		send(otherPlayer, holdBody(pitch, slot(tuesday, 20))).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Ödenmiş rezervasyon bırakılamaz (FR-36)")
	void doesNotReleasePaidBooking() throws Exception {
		long booking = holdId(slot(tuesday, 20));
		pay(booking).andExpect(status().isOk());

		release(booking).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_PAID"))
				.andExpect(jsonPath("$.detail").value("Bu saatin ödemesi alındı."));

		assertThat(statusOf(booking)).isEqualTo("CONFIRMED");
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyonu bırakma isteği hata vermez, kaydı değiştirmez")
	void ignoresReleaseOfCancelledBooking() throws Exception {
		long booking = holdId(slot(tuesday, 20));
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = player_id,
					cancelled_by_name = 'Örnek Oyuncu', cancelled_by_role = 'PLAYER'""");

		release(booking).andExpect(status().isNoContent());

		assertThat(statusOf(booking)).isEqualTo("CANCELLED");
	}

	// Yetki

	@Test
	@DisplayName("Oyuncu başkasının ayırdığı saati ve olmayan kaydı bırakamaz (FR-10)")
	void hidesHoldOfOtherPlayer() throws Exception {
		Booking otherHold = testBusinesses.addHold(pitch, slot(tuesday, 20), clock.instant().plusSeconds(200));

		release(otherHold.getId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		release(0).andExpect(status().isNotFound());

		assertThat(statusOf(otherHold.getId())).isEqualTo("HELD");
	}

	@Test
	@DisplayName("Saati yalnız oyuncu ayırır; sahip, çalışan ve yönetici 403, girişsiz istek 401 alır (FR-10)")
	void onlyPlayerHolds() throws Exception {
		List<User> others = List.of(business.getOwner(), testBusinesses.hire(business),
				testUsers.create(UserRole.ADMIN));
		String body = holdBody(pitch, slot(tuesday, 20));

		for (User user : others) {
			send(testUsers.login(user), body).andExpect(status().isForbidden());
		}
		send("", body).andExpect(status().isUnauthorized());

		assertThat(bookingRepository.count()).isZero();
	}

	@Test
	@DisplayName("İstek sürerken çalışan olan oyuncu saat ayıramaz (FR-61)")
	void rejectsPlayerWhoseRoleChanged() throws Exception {
		assertRejectedAfter("UPDATE users SET role = 'EMPLOYEE' WHERE id = ?");
	}

	@Test
	@DisplayName("İstek sürerken askıya alınan oyuncu saat ayıramaz (FR-71)")
	void rejectsPlayerWhoWasSuspended() throws Exception {
		assertRejectedAfter("UPDATE users SET suspended_at = now() WHERE id = ?");
	}

	// Aynı anda gelen istekler

	@Test
	@DisplayName("Aynı saate aynı anda gelen 8 oyuncudan yalnız biri alır, diğerlerine dolduğu bildirilir (FR-27)")
	void savesOnlyOneOfSimultaneousHolds() throws Exception {
		List<String> logins = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			logins.add(testUsers.login(testUsers.create(UserRole.PLAYER)));
		}
		String body = holdBody(pitch, slot(tuesday, 20));

		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (String login : logins) {
				responses.add(executor.submit(() -> resultOf(send(login, body))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("201");
		assertThat(results).filteredOn("409 SLOT_TAKEN"::equals).hasSize(7);
	}

	@Test
	@DisplayName("Aynı oyuncu iki sahadan aynı anda saat isterse tek ayırması kalır (FR-28)")
	void keepsOneHoldPerPlayer() throws Exception {
		Pitch otherPitch = testBusinesses.addPublishedPitch(business, "B Sahası");

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			// Hangisinin önce işleneceği belli değildir; on ayrı saatte denenir
			for (int hour = 10; hour < 20; hour++) {
				Instant startsAt = slot(tuesday, hour);
				Future<String> first = executor.submit(() -> resultOf(hold(pitch, startsAt)));
				Future<String> second = executor.submit(() -> resultOf(hold(otherPitch, startsAt)));

				List<String> results = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));

				assertThat(results).contains("201").isSubsetOf("201", "409 CONFLICT");
				assertThat(countHolds()).isEqualTo(1);
			}
		}
	}

	@Test
	@DisplayName("Aynı anda gelen yayından kaldırma ve ayırmadan yalnız biri olur (FR-21)")
	void savesUnpublicationOrHold() throws Exception {
		String owner = testUsers.login(business.getOwner());

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int i = 0; i < 10; i++) {
				Pitch newPitch = testBusinesses.addPublishedPitch(business);
				Future<String> hold = executor.submit(() -> resultOf(hold(newPitch, slot(tuesday, 20))));
				Future<String> unpublication = executor.submit(() -> resultOf(unpublish(owner, newPitch)));

				List<String> results = List.of(hold.get(30, TimeUnit.SECONDS),
						unpublication.get(30, TimeUnit.SECONDS));

				assertThat(results).isIn(List.of("201", "409 PITCH_HAS_BOOKINGS"),
						List.of("404 NOT_FOUND", "200"));
			}
		}
	}

	@Test
	@DisplayName("Aynı anda gelen ödeme ve bırakmadan yalnız biri olur (FR-28, FR-36)")
	void paysOrReleases() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int hour = 10; hour < 20; hour++) {
				long booking = holdId(slot(tuesday, hour));
				Future<String> payment = executor.submit(() -> resultOf(pay(booking)));
				Future<String> release = executor.submit(() -> resultOf(release(booking)));

				List<String> results = List.of(payment.get(30, TimeUnit.SECONDS), release.get(30, TimeUnit.SECONDS));

				assertThat(results).isIn(List.of("200", "409 BOOKING_ALREADY_PAID"),
						List.of("409 HOLD_EXPIRED", "204"));
			}
		}
	}

	// Yardımcılar

	private ResultActions hold(Instant startsAt) throws Exception {
		return hold(pitch, startsAt);
	}

	private ResultActions hold(Pitch pitch, Instant startsAt) throws Exception {
		return send(playerLogin, holdBody(pitch, startsAt));
	}

	private ResultActions send(String login, String body) throws Exception {
		return mvc.perform(post("/api/bookings").header("Authorization", login)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String holdBody(Pitch pitch, Instant startsAt) {
		return "{\"pitchId\": " + pitch.getId() + ", \"startsAt\": \"" + startsAt + "\"}";
	}

	/** Saati ayırır, oluşan kaydın kimliğini döndürür. */
	private long holdId(Instant startsAt) throws Exception {
		String body = hold(startsAt).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return JsonPath.<Integer>read(body, "$.id");
	}

	private ResultActions release(long bookingId) throws Exception {
		return mvc.perform(delete("/api/bookings/" + bookingId + "/hold").header("Authorization", playerLogin));
	}

	private ResultActions pay(long bookingId) throws Exception {
		return mvc.perform(post("/api/bookings/" + bookingId + "/payments").header("Authorization", playerLogin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "4111111111111111",
						 "expiry": "12/40", "cvv": "123"}""".formatted(UUID.randomUUID())));
	}

	private ResultActions unpublish(String owner, Pitch pitch) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/unpublish")
				.header("Authorization", owner));
	}

	/**
	 * Oyuncu saat ayırırken başka bir işlem onun hesabını değiştirir. Ayırma o işlemin bitmesini beklemeli,
	 * sonra 401 almalıdır.
	 */
	private void assertRejectedAfter(String userChange) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update(userChange, player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> hold(slot(tuesday, 20)));
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		}
		assertThat(bookingRepository.count()).isZero();
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	private String statusOf(long bookingId) {
		return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
	}

	private int countHolds() {
		return jdbc.queryForObject("SELECT count(*) FROM bookings WHERE status = 'HELD'", Integer.class);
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

}
