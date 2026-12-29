package com.sahabul.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.User;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.support.FakePushSender;
import com.sahabul.support.TestNotificationEvent;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** Anahtar, bildirimin hangi telefona gideceğini belirler ve o telefonun oturumuna yazılır. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakePushSender.class})
@SpringBootTest
@AutoConfigureMockMvc
class DeviceTokenTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakePushSender pushSender;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private ApplicationEventPublisher eventPublisher;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private User player;

	private String playerAuthorization;

	private User owner;

	private String ownerAuthorization;

	@BeforeEach
	void openSessions() {
		jdbc.execute("TRUNCATE users CASCADE");
		pushSender.reset();
		player = testUsers.create(UserRole.PLAYER);
		playerAuthorization = testUsers.login(player);
		owner = testUsers.create(UserRole.OWNER);
		ownerAuthorization = testUsers.login(owner);
	}

	@Test
	@DisplayName("Anahtar yalnız isteği gönderen oturuma yazılır (FR-56)")
	void savesTokenToOwnSession() throws Exception {
		testUsers.login(player);

		sendToken(playerAuthorization, "telefon-1").andExpect(status().isNoContent());

		assertThat(tokensOf(player)).containsExactly("telefon-1");
		assertThat(tokensOf(owner)).isEmpty();
	}

	@Test
	@DisplayName("Bir telefonun anahtarı yazılınca başka telefonların anahtarı durur (FR-56)")
	void keepsTokensOfOtherPhones() throws Exception {
		sendToken(ownerAuthorization, "sahibin-telefonu");

		sendToken(playerAuthorization, "telefon-1");

		assertThat(tokensOf(owner)).containsExactly("sahibin-telefonu");
		assertThat(tokensOf(player)).containsExactly("telefon-1");
	}

	@Test
	@DisplayName("Aynı telefonda başka hesaba girilince anahtar yeni hesabın oturumuna geçer (FR-56)")
	void movesTokenToNewAccount() throws Exception {
		sendToken(playerAuthorization, "telefon-1");

		sendToken(ownerAuthorization, "telefon-1").andExpect(status().isNoContent());

		assertThat(tokensOf(player)).isEmpty();
		assertThat(tokensOf(owner)).containsExactly("telefon-1");
	}

	@Test
	@DisplayName("Telefonun anahtarı değişince eskisi kalmaz (FR-56)")
	void replacesOldToken() throws Exception {
		sendToken(playerAuthorization, "eski-anahtar");

		sendToken(playerAuthorization, "yeni-anahtar");

		assertThat(tokensOf(player)).containsExactly("yeni-anahtar");
	}

	@Test
	@DisplayName("Uygulama her açılışta aynı anahtarı yeniden gönderebilir (FR-56)")
	void acceptsSameTokenAgain() throws Exception {
		sendToken(playerAuthorization, "telefon-1");

		sendToken(playerAuthorization, "telefon-1").andExpect(status().isNoContent());

		assertThat(tokensOf(player)).containsExactly("telefon-1");
	}

	@Test
	@DisplayName("FCM'nin geçersiz dediği anahtar silinir, diğer anahtar ve bildirim kaydı durur (FR-56)")
	void deletesUnregisteredToken() throws Exception {
		sendToken(playerAuthorization, "silinmis-uygulama");
		sendToken(testUsers.login(player), "telefon-1");
		pushSender.unregister("silinmis-uygulama");
		assertThat(tokensOf(player)).hasSize(2);

		publishEventFor(player);

		await().untilAsserted(() -> assertThat(tokensOf(player)).containsExactly("telefon-1"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isEqualTo(1);
	}

	@Test
	@DisplayName("Çıkış yapınca telefonun anahtarı da silinir (FR-56)")
	void logoutDeletesToken() throws Exception {
		sendToken(playerAuthorization, "telefon-1");

		mvc.perform(post("/api/auth/logout").header("Authorization", playerAuthorization));

		assertThat(tokensOf(player)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"token\": \"\"}", "{\"token\": \" \"}"})
	@DisplayName("Boş anahtar kabul edilmez (FR-56)")
	void rejectsBlankToken(String body) throws Exception {
		ResultActions response = sendBody(playerAuthorization, body);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("token"));
	}

	@Test
	@DisplayName("Anahtar en çok 512 karakter olabilir (FR-56)")
	void limitsTokenLength() throws Exception {
		sendToken(playerAuthorization, "a".repeat(512)).andExpect(status().isNoContent());
		sendToken(playerAuthorization, "a".repeat(513)).andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("Aynı anahtar iki hesaptan aynı anda gelince yalnız birinde kalır, diğeri 409 alır (FR-56)")
	void keepsTokenInOneSession() throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// Sahibin anahtarı yazılmış ama işlemi henüz bitmemiştir
			Future<ResultActions> request = transactions.execute(transaction -> {
				jdbc.update("UPDATE sessions SET fcm_token = 'telefon-1' WHERE user_id = ?", owner.getId());
				Future<ResultActions> waitingRequest = executor.submit(
						() -> sendToken(playerAuthorization, "telefon-1"));
				// Oyuncunun isteği, sahibin işleminin bitmesini bekler; 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			ResultActions response = request.get(10, TimeUnit.SECONDS);
			response.andExpect(status().isConflict());
			response.andExpect(jsonPath("$.code").value("CONFLICT"));
		}

		assertThat(tokensOf(owner)).containsExactly("telefon-1");
		assertThat(tokensOf(player)).isEmpty();
	}

	// Yardımcılar

	private ResultActions sendToken(String authorization, String token) throws Exception {
		return sendBody(authorization, """
				{"token": "%s"}
				""".formatted(token));
	}

	private ResultActions sendBody(String authorization, String body) throws Exception {
		return mvc.perform(put("/api/notifications/device-token")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private List<String> tokensOf(User user) {
		return jdbc.queryForList("SELECT fcm_token FROM sessions WHERE user_id = ? AND fcm_token IS NOT NULL",
				String.class, user.getId());
	}

	private void publishEventFor(User user) {
		TestNotificationEvent event = new TestNotificationEvent(NotificationType.BOOKING_CONFIRMED,
				List.of(user.getId()), 40L, "Rezervasyonun kesinleşti", "A Sahası, Cmt 26 Ara, 21:00");
		transactions.executeWithoutResult(transaction -> eventPublisher.publishEvent(event));
	}

}
