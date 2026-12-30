package com.sahabul.integration.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** RANDOM_PORT: bağlantının kopması yalnız gerçek bir sunucuyla denenebilir. Diğer testler MockMvc kullanır. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class PaymentTest {

	private static final String SUCCESSFUL_CARD = "4111111111111111";

	private static final String POOR_CARD = "4000000000009995";

	@LocalServerPort
	private int port;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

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

	// Kartın sonucu

	@Test
	@DisplayName("Başarılı kartla ödeme alınır ve rezervasyon kesinleşir (FR-36)")
	void confirmsBooking() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();

		pay(booking, requestId, SUCCESSFUL_CARD).andExpect(status().isOk())
				.andExpect(content().json("""
						{"status": "SUCCEEDED", "declineReason": null}""", JsonCompareMode.STRICT));

		assertThat(statusOf(booking)).isEqualTo("CONFIRMED");
		Map<String, Object> payment = jdbc.queryForMap("SELECT * FROM payments");
		assertThat(payment).containsEntry("booking_id", booking);
		assertThat(payment).containsEntry("request_id", requestId);
		assertThat(payment).containsEntry("status", "SUCCEEDED");
		assertThat(payment).containsEntry("decline_reason", null);
	}

	@ParameterizedTest
	@CsvSource({"4000000000009995, INSUFFICIENT_FUNDS", "4000000000000002, CARD_DECLINED",
			"5555555555554444, NOT_TEST_CARD"})
	@DisplayName("Reddedilen kartta neden bildirilir, saat ayrılmış kalır (FR-37)")
	void declinesCard(String cardNumber, String reason) throws Exception {
		long booking = hold(slot(tuesday, 20));

		pay(booking, UUID.randomUUID(), cardNumber).andExpect(status().isOk())
				.andExpect(content().json("{\"status\": \"DECLINED\", \"declineReason\": \"" + reason + "\"}",
						JsonCompareMode.STRICT));

		assertThat(statusOf(booking)).isEqualTo("HELD");
		assertThat(jdbc.queryForObject("SELECT decline_reason FROM payments", String.class)).isEqualTo(reason);
	}

	@Test
	@DisplayName("Kart reddedilince kalan süre içinde başka kartla ödenir, süre uzamaz (FR-28, FR-37)")
	void paysWithOtherCardAfterDecline() throws Exception {
		long booking = hold(slot(tuesday, 20));
		Instant expiresAt = holdExpiresAt(booking);

		pay(booking, UUID.randomUUID(), POOR_CARD);
		assertThat(holdExpiresAt(booking)).isEqualTo(expiresAt);
		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(jsonPath("$.status").value("SUCCEEDED"));

		assertThat(statusOf(booking)).isEqualTo("CONFIRMED");
		assertThat(countPayments()).isEqualTo(2);
	}

	@Test
	@DisplayName("Tutar istekten okunmaz; saat ayrıldığı andaki fiyatla ödenir (FR-19, FR-34)")
	void usesPriceOfBooking() throws Exception {
		long booking = hold(slot(tuesday, 20));
		jdbc.update("UPDATE pitches SET weekday_evening_price = 1700");

		send(booking, """
				{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "4111111111111111",
				 "expiry": "12/40", "cvv": "123", "amount": 1, "price": 1}""".formatted(UUID.randomUUID()))
				.andExpect(status().isOk());

		assertThat(jdbc.queryForObject("SELECT amount FROM payments", String.class)).isEqualTo("1500.00");
	}

	// Alanların kontrolü

	@Test
	@DisplayName("Boş alanlar kendi yazılarıyla reddedilir, ödeme denenmez (FR-32)")
	void rejectsEmptyFields() throws Exception {
		long booking = hold(slot(tuesday, 20));

		send(booking, "{\"cardHolder\": \"  \"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(5)))
				.andExpect(content().json("""
						{"fieldErrors": [
						  {"field": "requestId", "message": "Ödeme isteğinin kimliği eksik."},
						  {"field": "cardHolder", "message": "Kart üzerindeki ismi yaz."},
						  {"field": "cardNumber", "message": "Kart numarası geçersiz."},
						  {"field": "expiry", "message": "Son kullanma tarihini AA/YY olarak yaz."},
						  {"field": "cvv", "message": "CVV 3 hane olmalı."}
						]}"""));

		assertThat(countPayments()).isZero();
	}

	@ParameterizedTest
	@CsvSource({"cardNumber, 4111111111111112, Kart numarası geçersiz.",
			"cardNumber, 4111 1111 1111 1111, Kart numarası geçersiz.",
			"expiry, 13/40, Son kullanma tarihini AA/YY olarak yaz.",
			"expiry, 00/40, Son kullanma tarihini AA/YY olarak yaz.",
			"expiry, 1/40, Son kullanma tarihini AA/YY olarak yaz.",
			"expiry, 12/2040, Son kullanma tarihini AA/YY olarak yaz.",
			"cvv, 12, CVV 3 hane olmalı.",
			"cvv, 1234, CVV 3 hane olmalı.",
			"cvv, 12a, CVV 3 hane olmalı."})
	@DisplayName("Yanlış yazılan kart alanı kendi yazısıyla reddedilir (FR-33, FR-34)")
	void rejectsInvalidField(String field, String value, String message) throws Exception {
		long booking = hold(slot(tuesday, 20));
		// Doğru isteğin yalnız bir alanı bozulur
		String body = paymentBody(UUID.randomUUID(), SUCCESSFUL_CARD, "12/40", false)
				.replaceFirst("\"" + field + "\": \"[^\"]*\"", "\"" + field + "\": \"" + value + "\"");

		send(booking, body).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value(field))
				.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
	}

	@Test
	@DisplayName("Son kullanması bu ay olan kart geçerlidir, geçen ay olan değildir (FR-33)")
	void comparesExpiryWithThisMonth() throws Exception {
		long booking = hold(slot(tuesday, 20));
		DateTimeFormatter cardFormat = DateTimeFormatter.ofPattern("MM/yy");

		send(booking, paymentBody(UUID.randomUUID(), POOR_CARD, monday.minusMonths(1).format(cardFormat), false))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("expiry"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Son kullanma tarihi geçmiş."));
		send(booking, paymentBody(UUID.randomUUID(), POOR_CARD, monday.format(cardFormat), false))
				.andExpect(status().isOk());
	}

	// Süre ve 3 saat onayı

	@Test
	@DisplayName("Süre dolana kadar ödenir (FR-28)")
	void paysBeforeHoldExpires() throws Exception {
		long booking = hold(slot(tuesday, 20));
		clock.advance(Duration.ofSeconds(270));

		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Süresi dolmuş ayırma ödenemez, ödeme denemesi yazılmaz (FR-28)")
	void rejectsExpiredHold() throws Exception {
		long booking = hold(slot(tuesday, 20));
		// 1 saniye fazlası: Windows'un saati adım adım ilerler, tam 5 dakikada süre dolmamış görünebilir
		clock.advance(Duration.ofMinutes(5).plusSeconds(1));

		assertHoldExpired(booking);
	}

	@Test
	@DisplayName("Bırakılmış ayırma ödenemez (FR-28)")
	void rejectsReleasedHold() throws Exception {
		long booking = hold(slot(tuesday, 20));
		jdbc.update("UPDATE bookings SET status = 'EXPIRED'");

		assertHoldExpired(booking);
	}

	@Test
	@DisplayName("İptal edilmiş rezervasyon yeniden ödenemez")
	void rejectsCancelledBooking() throws Exception {
		long booking = hold(slot(tuesday, 20));
		cancel(booking);

		assertHoldExpired(booking);
	}

	@Test
	@DisplayName("Ayrıldıktan sonra maça 3 saatten az kalırsa ödemek için onay gerekir (FR-29)")
	void needsAcceptanceNearMatch() throws Exception {
		// Ayrılırken maça 3 saat 2 dakika, öderken 2 saat 59 dakika vardır
		clock.set(slot(monday, 17).minus(Duration.ofMinutes(2)));
		long booking = hold(slot(monday, 20));
		clock.advance(Duration.ofMinutes(3));

		assertAcceptanceNeeded(booking);
		payAccepted(booking).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCEEDED"));
	}

	@Test
	@DisplayName("Maç, süre dolmadan başlasa da ödenir; onay yine gerekir (FR-28, FR-29)")
	void paysAfterMatchStarts() throws Exception {
		clock.set(slot(monday, 20).minus(Duration.ofMinutes(3)));
		long booking = hold(slot(monday, 20));
		clock.advance(Duration.ofMinutes(4));

		assertAcceptanceNeeded(booking);
		payAccepted(booking).andExpect(status().isOk());

		assertThat(statusOf(booking)).isEqualTo("CONFIRMED");
	}

	@Test
	@DisplayName("Sahibi sonradan askıya alınan sahada önceden ayrılmış saat ödenir (FR-70)")
	void paysWhenOwnerIsSuspended() throws Exception {
		long booking = hold(slot(tuesday, 20));
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", business.getOwner().getId());

		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(status().isOk());

		assertThat(statusOf(booking)).isEqualTo("CONFIRMED");
	}

	// Tekrar gelen istek

	@Test
	@DisplayName("Aynı istek yeniden gelirse kart denenmez, ilk sonuç döner (FR-35)")
	void returnsFirstResult() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();
		pay(booking, requestId, POOR_CARD);

		pay(booking, requestId, SUCCESSFUL_CARD).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DECLINED"));

		assertThat(countPayments()).isEqualTo(1);
		assertThat(statusOf(booking)).isEqualTo("HELD");
	}

	@Test
	@DisplayName("Rezervasyon iptal edildikten sonra da aynı istek ilk sonucu alır (FR-35)")
	void returnsFirstResultAfterCancellation() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();
		pay(booking, requestId, SUCCESSFUL_CARD);
		cancel(booking);

		pay(booking, requestId, SUCCESSFUL_CARD).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUCCEEDED"));
	}

	@Test
	@DisplayName("Başka rezervasyonun ödeme kimliği kullanılamaz (FR-35)")
	void rejectsRequestIdOfOtherBooking() throws Exception {
		UUID requestId = UUID.randomUUID();
		pay(hold(slot(tuesday, 20)), requestId, SUCCESSFUL_CARD);
		long otherBooking = hold(slot(tuesday, 21));

		pay(otherBooking, requestId, SUCCESSFUL_CARD).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));

		assertThat(statusOf(otherBooking)).isEqualTo("HELD");
	}

	@Test
	@DisplayName("Ödenmiş rezervasyon ikinci kez ödenemez (FR-35)")
	void rejectsSecondPayment() throws Exception {
		long booking = hold(slot(tuesday, 20));
		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD);

		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_ALREADY_PAID"));
	}

	@Test
	@DisplayName("Aynı istek aynı anda 6 kez gelirse tek ödeme ve tek bildirim oluşur (FR-35)")
	void savesSameRequestOnce() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();
		List<UUID> sameRequests = List.of(requestId, requestId, requestId, requestId, requestId, requestId);

		List<String> results = payTogether(booking, sameRequests);

		assertThat(results).hasSize(6).containsOnly("200 SUCCEEDED");
		assertThat(countPayments()).isEqualTo(1);
		assertThat(countNotifications(player)).isEqualTo(1);
	}

	@Test
	@DisplayName("Farklı 6 ödeme isteği aynı anda gelirse yalnız biri ödeme alır (FR-35)")
	void acceptsOneOfDifferentRequests() throws Exception {
		long booking = hold(slot(tuesday, 20));
		List<UUID> requests = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
				UUID.randomUUID(), UUID.randomUUID());

		List<String> results = payTogether(booking, requests);

		assertThat(results).containsOnlyOnce("200 SUCCEEDED");
		assertThat(results).filteredOn("409 BOOKING_ALREADY_PAID"::equals).hasSize(5);
		assertThat(countPayments()).isEqualTo(1);
	}

	// Sonucu sorma

	@Test
	@DisplayName("Biten ödemenin sonucu sorulur (FR-38)")
	void tellsResult() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID declinedRequest = UUID.randomUUID();
		UUID successfulRequest = UUID.randomUUID();
		pay(booking, declinedRequest, POOR_CARD);
		pay(booking, successfulRequest, SUCCESSFUL_CARD);

		askResult(booking, declinedRequest).andExpect(status().isOk()).andExpect(content().json("""
				{"status": "DECLINED", "declineReason": "INSUFFICIENT_FUNDS"}""", JsonCompareMode.STRICT));
		askResult(booking, successfulRequest).andExpect(status().isOk()).andExpect(content().json("""
				{"status": "SUCCEEDED", "declineReason": null}""", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Ödeme sürerken sorulan sonuç, ödemenin bitmesini bekler (FR-38)")
	void waitsForRunningPayment() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> result = transactions.execute(transaction -> {
				// Süren ödeme: rezervasyonu kilitler, ödemeyi yazar, henüz bitmemiştir
				jdbc.queryForList("SELECT id FROM bookings WHERE id = ? FOR UPDATE", booking);
				jdbc.update("""
						INSERT INTO payments (booking_id, request_id, amount, status)
						VALUES (?, ?, 1500, 'SUCCEEDED')""", booking, requestId);
				Future<ResultActions> waitingRequest = executor.submit(() -> askResult(booking, requestId));
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			result.get(10, TimeUnit.SECONDS).andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("SUCCEEDED"));
		}
	}

	@Test
	@DisplayName("Bilinmeyen ödemenin ve başka rezervasyonun ödemesinin sonucu 404'tür (FR-38)")
	void hidesUnknownResult() throws Exception {
		UUID requestId = UUID.randomUUID();
		pay(hold(slot(tuesday, 20)), requestId, SUCCESSFUL_CARD);
		long otherBooking = hold(slot(tuesday, 21));

		askResult(otherBooking, UUID.randomUUID()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		askResult(otherBooking, requestId).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Oyuncu başkasının saatini ödeyemez, ödemesinin sonucunu göremez (FR-10)")
	void hidesPaymentOfOtherPlayer() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();
		pay(booking, requestId, POOR_CARD);

		playerLogin = testUsers.login(testUsers.create(UserRole.PLAYER));

		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(status().isNotFound());
		askResult(booking, requestId).andExpect(status().isNotFound());
		assertThat(statusOf(booking)).isEqualTo("HELD");
	}

	@Test
	@DisplayName("İstek gönderilip bağlantı koparsa ödeme yine tamamlanır (FR-38)")
	void completesPaymentAfterDisconnect() throws Exception {
		long booking = hold(slot(tuesday, 20));
		UUID requestId = UUID.randomUUID();

		transactions.executeWithoutResult(transaction -> {
			// Rezervasyon kilitliyken ödeme bitemez; bağlantı ödeme sürerken kapanmış olur
			jdbc.queryForList("SELECT id FROM bookings WHERE id = ? FOR UPDATE", booking);
			sendAndDisconnect(booking, paymentBody(requestId, SUCCESSFUL_CARD, "12/40", false));
		});

		await().untilAsserted(() -> assertThat(statusOf(booking)).isEqualTo("CONFIRMED"));
		askResult(booking, requestId).andExpect(jsonPath("$.status").value("SUCCEEDED"));
	}

	// Bildirim

	@Test
	@DisplayName("Kesinleşen rezervasyon oyuncuya, sahibe ve şu anki çalışana bildirilir (FR-58)")
	void notifiesPlayerAndBusiness() throws Exception {
		User employee = testBusinesses.hire(business);
		User formerEmployee = testUsers.create(UserRole.EMPLOYEE);
		Employee endedJob = testBusinesses.hire(business, formerEmployee);
		jdbc.update("UPDATE employees SET ended_at = now() WHERE id = ?", endedJob.getId());
		User employeeOfOtherBusiness = testBusinesses.hire(testBusinesses.create());
		long booking = hold(slot(tuesday, 20));

		pay(booking, UUID.randomUUID(), SUCCESSFUL_CARD);

		assertNotified(player, booking, "BOOKING_CONFIRMED", "Örnek Halı Saha · A Sahası, Sal ");
		assertNotified(business.getOwner(), booking, "NEW_BOOKING", "A Sahası, Sal ");
		assertNotified(employee, booking, "NEW_BOOKING", "A Sahası, Sal ");
		assertThat(countNotifications(formerEmployee)).isZero();
		assertThat(countNotifications(employeeOfOtherBusiness)).isZero();
	}

	@Test
	@DisplayName("Reddedilen kartta kimseye bildirim gitmez (FR-58)")
	void sendsNoNotificationWhenDeclined() throws Exception {
		pay(hold(slot(tuesday, 20)), UUID.randomUUID(), POOR_CARD);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isZero();
	}

	// Yardımcılar

	/** Oyuncu saati ayırır; kaydın kimliği döner. */
	private long hold(Instant startsAt) throws Exception {
		String body = mvc.perform(post("/api/bookings").header("Authorization", playerLogin)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"pitchId\": " + pitch.getId() + ", \"startsAt\": \"" + startsAt + "\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.<Integer>read(body, "$.id");
	}

	private ResultActions pay(long bookingId, UUID requestId, String cardNumber) throws Exception {
		return send(bookingId, paymentBody(requestId, cardNumber, "12/40", false));
	}

	/** Oyuncu, iptal ve iade edilemeyeceğini kabul ederek öder. */
	private ResultActions payAccepted(long bookingId) throws Exception {
		return send(bookingId, paymentBody(UUID.randomUUID(), SUCCESSFUL_CARD, "12/40", true));
	}

	private ResultActions send(long bookingId, String body) throws Exception {
		return mvc.perform(post("/api/bookings/" + bookingId + "/payments").header("Authorization", playerLogin)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private String paymentBody(UUID requestId, String cardNumber, String expiry, boolean accepted) {
		return """
				{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "%s", "expiry": "%s", "cvv": "123",
				 "nonRefundableAccepted": %s}""".formatted(requestId, cardNumber, expiry, accepted);
	}

	private ResultActions askResult(long bookingId, UUID requestId) throws Exception {
		return mvc.perform(get("/api/bookings/" + bookingId + "/payments/" + requestId)
				.header("Authorization", playerLogin));
	}

	/** Ödemeleri aynı anda gönderir. Sonuçlar "200 SUCCEEDED" veya "409 BOOKING_ALREADY_PAID" gibidir. */
	private List<String> payTogether(long bookingId, List<UUID> requestIds) throws Exception {
		List<String> results = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(requestIds.size())) {
			List<Future<String>> responses = new ArrayList<>();
			for (UUID requestId : requestIds) {
				responses.add(executor.submit(() -> resultOf(pay(bookingId, requestId, SUCCESSFUL_CARD))));
			}
			for (Future<String> response : responses) {
				results.add(response.get(30, TimeUnit.SECONDS));
			}
		}
		return results;
	}

	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, status == 200 ? "$.status" : "$.code");
	}

	/** İsteği gerçek sunucuya gönderir, sunucu onu işlemeye başlayınca cevabı beklemeden bağlantıyı kapatır. */
	private void sendAndDisconnect(long bookingId, String body) {
		byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
		String headers = "POST /api/bookings/" + bookingId + "/payments HTTP/1.1\r\n"
				+ "Host: localhost\r\n"
				+ "Authorization: " + playerLogin + "\r\n"
				+ "Content-Type: application/json\r\n"
				+ "Content-Length: " + bodyBytes.length + "\r\n\r\n";
		try (Socket socket = new Socket("localhost", port)) {
			socket.getOutputStream().write(headers.getBytes(StandardCharsets.UTF_8));
			socket.getOutputStream().write(bodyBytes);
			socket.getOutputStream().flush();
			// Veritabanında kilit bekleyen bir işlem görülünce ödeme başlamış demektir
			await().until(() -> jdbc.queryForObject(
					"SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'", Integer.class) == 1);
		} catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private void cancel(long bookingId) {
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = player_id,
					cancelled_by_name = 'Örnek Oyuncu', cancelled_by_role = 'PLAYER' WHERE id = ?""", bookingId);
	}

	private void assertHoldExpired(long bookingId) throws Exception {
		pay(bookingId, UUID.randomUUID(), SUCCESSFUL_CARD).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("HOLD_EXPIRED"))
				.andExpect(jsonPath("$.detail").value("Süre doldu."));
		assertThat(countPayments()).isZero();
	}

	/** Onayı göndermeyen ve onay vermeyen istek reddedilir, ödeme denenmez. */
	private void assertAcceptanceNeeded(long bookingId) throws Exception {
		String withoutAcceptance = """
				{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "4111111111111111",
				 "expiry": "12/40", "cvv": "123"}""".formatted(UUID.randomUUID());
		String notAccepted = paymentBody(UUID.randomUUID(), SUCCESSFUL_CARD, "12/40", false);

		for (String body : List.of(withoutAcceptance, notAccepted)) {
			send(bookingId, body).andExpect(status().isUnprocessableContent())
					.andExpect(jsonPath("$.code").value("NON_REFUNDABLE_NOT_ACCEPTED"))
					.andExpect(jsonPath("$.detail").value("Ödemek için bu kutuyu işaretle."));
		}
		assertThat(countPayments()).isZero();
	}

	/** Kişiye bu rezervasyon için tek bildirim yazılmıştır. */
	private void assertNotified(User user, long bookingId, String type, String bodyStart) {
		Map<String, Object> notification = jdbc.queryForMap("SELECT * FROM notifications WHERE user_id = ?",
				user.getId());
		assertThat(notification).containsEntry("type", type);
		assertThat(notification).containsEntry("target_type", "BOOKING");
		assertThat(notification).containsEntry("target_id", bookingId);
		assertThat(notification.get("body").toString()).startsWith(bodyStart).endsWith("20:00");
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	private String statusOf(long bookingId) {
		return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
	}

	private Instant holdExpiresAt(long bookingId) {
		return jdbc.queryForObject("SELECT hold_expires_at FROM bookings WHERE id = ?", Timestamp.class,
				bookingId).toInstant();
	}

	private int countPayments() {
		return jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class);
	}

	private int countNotifications(User user) {
		return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class,
				user.getId());
	}

}
