package com.sahabul.integration.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class CancellationTest {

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

	private User player;

	private User employee;

	private User admin;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	/** Her test pazartesi öğlen başlar. Saha yayındadır ve her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitchAndUsers() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(slot(12));
		business = testBusinesses.create();
		employee = testBusinesses.hire(business);
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		admin = testUsers.create(UserRole.ADMIN);
	}

	// Oyuncunun iptali

	@Test
	@DisplayName("Oyuncu iptal eder, ücretin tamamı aynı anda iade edilir (FR-41, FR-44)")
	void playerCancels() throws Exception {
		long booking = book(slot(20));

		cancel(player, booking).andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(booking))
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.cancellable").value(false))
				.andExpect(jsonPath("$.cancellation.role").value("PLAYER"))
				.andExpect(jsonPath("$.cancellation.reason").isEmpty())
				.andExpect(jsonPath("$.refund.amount").value(1500))
				.andExpect(jsonPath("$.refund.refundedAt").isNotEmpty());

		Map<String, Object> row = bookingRow(booking);
		assertThat(row).containsEntry("status", "CANCELLED");
		assertThat(row).containsEntry("cancelled_by_user_id", player.getId());
		assertThat(row).containsEntry("cancelled_by_name", player.getFullName());
		assertThat(row).containsEntry("cancelled_by_role", "PLAYER");
		assertThat(row).containsEntry("cancel_reason", null);
		assertThat(refundAmounts()).containsExactly("1500.00");
		// İade tarihi, iptal tarihiyle aynıdır
		assertThat(jdbc.queryForList("SELECT created_at FROM refunds")).containsExactly(
				Map.of("created_at", row.get("cancelled_at")));
	}

	@Test
	@DisplayName("İade, sahanın şimdiki fiyatı değil, ödenen tutardır (FR-44)")
	void refundsPaidAmount() throws Exception {
		long booking = book(slot(20));
		jdbc.update("UPDATE pitches SET weekday_evening_price = 1700");
		// Rezervasyondaki fiyat da değişse iade ödemeye bakar
		jdbc.update("UPDATE bookings SET price = 1700");

		cancel(player, booking).andExpect(jsonPath("$.refund.amount").value(1500));

		assertThat(refundAmounts()).containsExactly("1500.00");
	}

	@Test
	@DisplayName("Reddedilen kart denemesi iade edilmez (FR-44)")
	void ignoresDeclinedPayment() throws Exception {
		long booking = hold(slot(20));
		pay(booking, "4000000000000002");
		pay(booking, "4111111111111111");

		cancel(player, booking).andExpect(status().isOk());

		assertThat(refundAmounts()).containsExactly("1500.00");
	}

	@Test
	@DisplayName("Maça 3 saatten az kaldıysa oyuncu iptal edemez, hiçbir şey değişmez (FR-41)")
	void playerCannotCancelLate() throws Exception {
		long booking = book(slot(20));
		clock.set(slot(17).plusSeconds(1));

		cancel(player, booking).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CANCEL_WINDOW_CLOSED"))
				.andExpect(jsonPath("$.detail").value("Maça 3 saatten az kaldığı için iptal edilemez."));

		assertThat(bookingRow(booking)).containsEntry("status", "CONFIRMED");
		assertThat(refundAmounts()).isEmpty();
	}

	// İşletmenin ve yöneticinin iptali

	@Test
	@DisplayName("Sahip, çalışan ve yönetici gerekçeyle iptal eder, ücret iade edilir (FR-42, FR-69)")
	void staffCancels() throws Exception {
		int hour = 18;
		for (User user : List.of(business.getOwner(), employee, admin)) {
			long booking = book(slot(hour++));

			staffCancel(user, booking, "  Zemin bakımı ").andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("CANCELLED"))
					.andExpect(jsonPath("$.cancellation.name").value(user.getFullName()))
					.andExpect(jsonPath("$.cancellation.reason").value("Zemin bakımı"));

			Map<String, Object> row = bookingRow(booking);
			assertThat(row).containsEntry("cancelled_by_user_id", user.getId());
			assertThat(row).containsEntry("cancelled_by_role", user.getRole().name());
			assertThat(row).containsEntry("cancel_reason", "Zemin bakımı");
		}
		assertThat(refundAmounts()).containsExactly("1500.00", "1500.00", "1500.00");
	}

	@Test
	@DisplayName("İşletme iptal edince oyuncu iadesini ve gerekçeyi görür (FR-44)")
	void playerSeesRefund() throws Exception {
		long booking = book(slot(20));
		staffCancel(employee, booking, "Zemin bakımı");

		mvc.perform(get("/api/bookings/" + booking).header("Authorization", testUsers.login(player)))
				.andExpect(jsonPath("$.cancellation.role").value("EMPLOYEE"))
				.andExpect(jsonPath("$.cancellation.reason").value("Zemin bakımı"))
				.andExpect(jsonPath("$.refund.amount").value(1500));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"reason\": \"\"}", "{\"reason\": \"   \"}"})
	@DisplayName("Gerekçe yazılmadan iptal edilemez (FR-42)")
	void needsReason(String body) throws Exception {
		long booking = book(slot(20));

		sendStaffCancel(employee, booking, body).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("reason"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Gerekçeyi yaz."));

		assertThat(bookingRow(booking)).containsEntry("status", "CONFIRMED");
	}

	@Test
	@DisplayName("Gerekçe en çok 500 karakterdir (FR-42)")
	void limitsReason() throws Exception {
		long booking = book(slot(20));

		staffCancel(employee, booking, "x".repeat(501)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Gerekçe en çok 500 karakter olabilir."));
		staffCancel(employee, booking, "x".repeat(500)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("İşletme ve yönetici maç başlayana kadar iptal eder, başlayınca edemez (FR-42, FR-69)")
	void staffCannotCancelStartedMatch() throws Exception {
		long firstMatch = book(slot(19));
		long secondMatch = book(slot(20));

		clock.set(slot(19).minusSeconds(60));
		staffCancel(employee, firstMatch, "Zemin bakımı").andExpect(status().isOk());

		clock.set(slot(20));
		for (User user : List.of(business.getOwner(), employee, admin)) {
			staffCancel(user, secondMatch, "Zemin bakımı").andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.code").value("MATCH_STARTED"))
					.andExpect(jsonPath("$.detail").value("Maç başladığı için iptal edilemez."));
		}
		assertThat(bookingRow(secondMatch)).containsEntry("status", "CONFIRMED");
	}

	@Test
	@DisplayName("Sahibi askıdaki çalışan rezervasyonu iptal eder (FR-70)")
	void employeeOfSuspendedOwnerCancels() throws Exception {
		long booking = book(slot(20));
		suspend(business.getOwner());

		staffCancel(employee, booking, "Zemin bakımı").andExpect(status().isOk());
	}

	@Test
	@DisplayName("Telefon rezervasyonunun iptalinde iade ve müşteriye bildirim yoktur (FR-42, FR-69)")
	void doesNotRefundPhoneBooking() throws Exception {
		Booking first = testBusinesses.addPhoneBooking(pitch, slot(20));
		Booking second = testBusinesses.addPhoneBooking(pitch, slot(21));

		staffCancel(employee, first.getId(), "Müşteri vazgeçti").andExpect(status().isOk());
		assertThat(countNotifications()).isZero();
		// Yöneticinin iptali işletmeye yine bildirilir
		staffCancel(admin, second.getId(), "Müşteri vazgeçti").andExpect(status().isOk());

		assertThat(refundAmounts()).isEmpty();
		assertThat(notificationsOf(business.getOwner())).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(notificationsOf(employee)).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(countNotifications()).isEqualTo(2);
	}

	@Test
	@DisplayName("İptal edenin adı sonradan değişse de kayıtta iptal anındaki ad kalır")
	void keepsNameOfCanceller() throws Exception {
		long booking = book(slot(20));
		staffCancel(employee, booking, "Zemin bakımı");

		jdbc.update("UPDATE users SET full_name = 'Yeni Ad' WHERE id = ?", employee.getId());

		mvc.perform(get("/api/bookings/" + booking).header("Authorization", testUsers.login(admin)))
				.andExpect(jsonPath("$.cancellation.name").value(employee.getFullName()));
	}

	// Saatin boşalması

	@Test
	@DisplayName("İptal edilen saati başka oyuncu hemen ayırır (FR-43)")
	void reopensSlotForPlayers() throws Exception {
		cancel(player, book(slot(20))).andExpect(status().isOk());

		player = testUsers.create(UserRole.PLAYER);

		// hold, 201 dönmezse testi düşürür
		hold(slot(20));
	}

	@Test
	@DisplayName("İptal edilen saate hemen telefon rezervasyonu girilir (FR-43)")
	void reopensSlotForPhoneBooking() throws Exception {
		staffCancel(employee, book(slot(20)), "Zemin bakımı").andExpect(status().isOk());

		mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/phone-bookings")
				.header("Authorization", testUsers.login(employee))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"startsAt": "%s", "customerName": "Örnek Müşteri", "customerPhone": "+905550000009"}"""
						.formatted(slot(20)))).andExpect(status().isCreated());
	}

	// Bildirim

	@Test
	@DisplayName("Oyuncu iptal edince ona iade, sahibe ve şu anki çalışana iptal bildirilir (FR-58)")
	void notifiesWhenPlayerCancels() throws Exception {
		User formerEmployee = testUsers.create(UserRole.EMPLOYEE);
		Employee endedJob = testBusinesses.hire(business, formerEmployee);
		jdbc.update("UPDATE employees SET ended_at = now() WHERE id = ?", endedJob.getId());
		long booking = book(slot(20));
		clearNotifications();

		cancel(player, booking);

		assertThat(notificationsOf(player)).containsExactly("REFUND_ISSUED");
		assertThat(notificationsOf(business.getOwner())).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(notificationsOf(employee)).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(countNotifications()).isEqualTo(3);
		assertThat(jdbc.queryForList("SELECT DISTINCT target_id FROM notifications", Long.class))
				.containsExactly(booking);
		assertThat(bodyOf(player, "REFUND_ISSUED")).isEqualTo("1.500 TL kartına iade edildi.");
		assertThat(bodyOf(employee, "BOOKING_CANCELLED_FOR_BUSINESS")).startsWith("A Sahası, Pzt ").endsWith("20:00");
	}

	@Test
	@DisplayName("Sahip veya çalışan iptal edince yalnız oyuncuya iptal, sonra iade bildirilir (FR-58)")
	void notifiesWhenBusinessCancels() throws Exception {
		int hour = 18;
		for (User user : List.of(business.getOwner(), employee)) {
			long booking = book(slot(hour++));
			clearNotifications();

			staffCancel(user, booking, "Zemin bakımı");

			assertThat(notificationsOf(player)).containsExactly("BOOKING_CANCELLED", "REFUND_ISSUED");
			assertThat(countNotifications()).isEqualTo(2);
			assertThat(bodyOf(player, "BOOKING_CANCELLED")).startsWith("Örnek Halı Saha · A Sahası, Pzt ");
		}
	}

	@Test
	@DisplayName("Yönetici iptal edince oyuncuya ve işletmeye bildirilir (FR-58)")
	void notifiesWhenAdminCancels() throws Exception {
		long booking = book(slot(20));
		clearNotifications();

		staffCancel(admin, booking, "Zemin bakımı");

		assertThat(notificationsOf(player)).containsExactly("BOOKING_CANCELLED", "REFUND_ISSUED");
		assertThat(notificationsOf(business.getOwner())).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(notificationsOf(employee)).containsExactly("BOOKING_CANCELLED_FOR_BUSINESS");
		assertThat(countNotifications()).isEqualTo(4);
	}

	@Test
	@DisplayName("Askıya alınmış oyuncunun rezervasyonu iptal edilince iade ve bildirim yine yazılır (FR-61)")
	void refundsSuspendedPlayer() throws Exception {
		long booking = book(slot(20));
		suspend(player);
		clearNotifications();

		staffCancel(employee, booking, "Zemin bakımı").andExpect(status().isOk());

		assertThat(refundAmounts()).containsExactly("1500.00");
		assertThat(notificationsOf(player)).containsExactly("BOOKING_CANCELLED", "REFUND_ISSUED");
	}

	// İkinci iptal

	@Test
	@DisplayName("İptal edilmiş rezervasyon yeniden iptal edilemez (FR-44)")
	void rejectsSecondCancellation() throws Exception {
		long booking = book(slot(20));
		cancel(player, booking);

		cancel(player, booking).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"))
				.andExpect(jsonPath("$.detail").value("Bu rezervasyon zaten iptal edilmiş."));
		staffCancel(employee, booking, "Zemin bakımı").andExpect(status().isConflict());

		assertThat(bookingRow(booking)).containsEntry("cancelled_by_role", "PLAYER");
	}

	@Test
	@DisplayName("Süresi geçmiş olsa da iptal edilmiş rezervasyonda iptal edildiği bildirilir")
	void tellsCancellationBeforeTimeLimit() throws Exception {
		long booking = book(slot(20));
		cancel(player, booking);
		clock.set(slot(20));

		cancel(player, booking).andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"));
		staffCancel(employee, booking, "Zemin bakımı")
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_CANCELLED"));
	}

	@Test
	@DisplayName("Oyuncu ve işletme aynı anda iptal ederse yalnız biri olur, tek iade yapılır (FR-44)")
	void savesOneOfPlayerAndStaffCancellations() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			// Hangisinin önce işleneceği belli değildir; altı ayrı saatte denenir
			for (int hour = 16; hour < 22; hour++) {
				long booking = book(slot(hour));
				Future<String> byPlayer = executor.submit(() -> resultOf(cancel(player, booking)));
				Future<String> byStaff = executor
						.submit(() -> resultOf(staffCancel(employee, booking, "Zemin bakımı")));

				List<String> results = List.of(byPlayer.get(30, TimeUnit.SECONDS), byStaff.get(30, TimeUnit.SECONDS));

				assertThat(results).containsExactlyInAnyOrder("200", "409 BOOKING_ALREADY_CANCELLED");
			}
		}
		assertThat(refundAmounts()).hasSize(6);
	}

	@Test
	@DisplayName("Oyuncunun aynı anda gelen 8 iptal isteğinden yalnız biri iptal eder (FR-44)")
	void savesOneOfSimultaneousCancellations() throws Exception {
		long booking = book(slot(20));
		clearNotifications();

		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> resultOf(cancel(player, booking))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}

		assertThat(results).containsOnlyOnce("200");
		assertThat(results).filteredOn("409 BOOKING_ALREADY_CANCELLED"::equals).hasSize(7);
		assertThat(refundAmounts()).hasSize(1);
		assertThat(notificationsOf(player)).containsExactly("REFUND_ISSUED");
	}

	// Yetki

	@Test
	@DisplayName("Oyuncu işletmenin, işletme ve yönetici oyuncunun iptal adresini kullanamaz (FR-10)")
	void separatesCancellationsByRole() throws Exception {
		long booking = book(slot(20));

		staffCancel(player, booking, "Zemin bakımı").andExpect(status().isForbidden());
		for (User user : List.of(business.getOwner(), employee, admin)) {
			cancel(user, booking).andExpect(status().isForbidden());
		}

		assertThat(bookingRow(booking)).containsEntry("status", "CONFIRMED");
	}

	@Test
	@DisplayName("Başka oyuncu 404, başka işletme 403 alır, rezervasyon değişmez (FR-10)")
	void rejectsStrangers() throws Exception {
		long booking = book(slot(20));
		Business otherBusiness = testBusinesses.create();

		cancel(testUsers.create(UserRole.PLAYER), booking).andExpect(status().isNotFound());
		staffCancel(otherBusiness.getOwner(), booking, "Zemin bakımı").andExpect(status().isForbidden());
		staffCancel(testBusinesses.hire(otherBusiness), booking, "Zemin bakımı").andExpect(status().isForbidden());

		assertThat(bookingRow(booking)).containsEntry("status", "CONFIRMED");
	}

	@Test
	@DisplayName("Ödenmemiş ayırma ve olmayan kayıt iptal edilemez, 404 alır (FR-31)")
	void hidesUnconfirmedBooking() throws Exception {
		long booking = hold(slot(20));

		for (String status : List.of("HELD", "EXPIRED")) {
			jdbc.update("UPDATE bookings SET status = ?", status);

			cancel(player, booking).andExpect(status().isNotFound());
			staffCancel(employee, booking, "Zemin bakımı").andExpect(status().isNotFound());
		}
		staffCancel(admin, 0, "Zemin bakımı").andExpect(status().isNotFound());
	}

	// Yardımcılar

	/** Oyuncu saati ayırır ve öder; rezervasyonun kimliği döner. */
	private long book(Instant startsAt) throws Exception {
		long booking = hold(startsAt);
		pay(booking, "4111111111111111");
		return booking;
	}

	private long hold(Instant startsAt) throws Exception {
		String body = mvc.perform(post("/api/bookings").header("Authorization", testUsers.login(player))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"pitchId\": " + pitch.getId() + ", \"startsAt\": \"" + startsAt + "\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.<Integer>read(body, "$.id");
	}

	private void pay(long bookingId, String cardNumber) throws Exception {
		mvc.perform(post("/api/bookings/" + bookingId + "/payments").header("Authorization", testUsers.login(player))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "%s", "expiry": "12/40",
						 "cvv": "123"}""".formatted(UUID.randomUUID(), cardNumber))).andExpect(status().isOk());
	}

	/** Oyuncunun iptal adresi. */
	private ResultActions cancel(User user, long bookingId) throws Exception {
		return mvc.perform(post("/api/bookings/" + bookingId + "/cancel")
				.header("Authorization", testUsers.login(user)));
	}

	/** İşletmenin ve yöneticinin iptal adresi. */
	private ResultActions staffCancel(User user, long bookingId, String reason) throws Exception {
		return sendStaffCancel(user, bookingId, "{\"reason\": \"" + reason + "\"}");
	}

	private ResultActions sendStaffCancel(User user, long bookingId, String body) throws Exception {
		return mvc.perform(post("/api/bookings/" + bookingId + "/staff-cancel")
				.header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** "200" veya hata kodu varsa "409 BOOKING_ALREADY_CANCELLED" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

	private void suspend(User user) {
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", user.getId());
	}

	private Map<String, Object> bookingRow(long bookingId) {
		return jdbc.queryForMap("SELECT * FROM bookings WHERE id = ?", bookingId);
	}

	private List<String> refundAmounts() {
		return jdbc.queryForList("SELECT amount FROM refunds", String.class);
	}

	/** Kişinin bildirimlerinin türleri, yazıldıkları sırayla. */
	private List<String> notificationsOf(User user) {
		return jdbc.queryForList("SELECT type FROM notifications WHERE user_id = ? ORDER BY id", String.class,
				user.getId());
	}

	private String bodyOf(User user, String type) {
		return jdbc.queryForObject("SELECT body FROM notifications WHERE user_id = ? AND type = ?", String.class,
				user.getId(), type);
	}

	private int countNotifications() {
		return jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
	}

	/** Rezervasyon yapılırken yazılan bildirimler silinir; geriye yalnız iptalinkiler kalır. */
	private void clearNotifications() {
		jdbc.update("DELETE FROM notifications");
	}

	/** Pazartesi gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(monday, hour);
	}

}
