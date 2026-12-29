package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class LoginTest {

	private static final String EMAIL = "oyuncu@example.com";

	private static final String PASSWORD = "parola12";

	private static final String WRONG_PASSWORD = "yanlis12";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	private User player;

	/** Her test boş veritabanıyla ve tek oyuncuyla başlar. */
	@BeforeEach
	void savePlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		player.setEmail(EMAIL);
		player.setPasswordHash(passwordEncoder.encode(PASSWORD));
		userRepository.save(player);
	}

	// Giriş ve çıkış

	@Test
	@DisplayName("Doğru e-posta ve parolayla oturum açılır (FR-06)")
	void opensSession() throws Exception {
		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.token").isNotEmpty());
		response.andExpect(jsonPath("$.account.email").value(EMAIL));
		response.andExpect(jsonPath("$.account.role").value("PLAYER"));
	}

	@Test
	@DisplayName("Girişte e-postanın büyük harfle yazılması sorun olmaz (FR-06)")
	void ignoresEmailCase() throws Exception {
		ResultActions response = login(" Oyuncu@EXAMPLE.com ", PASSWORD);

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Çıkış yapılınca oturumun anahtarı geçersiz olur (FR-06)")
	void logoutClosesSession() throws Exception {
		String authorization = "Bearer " + tokenOf(login(EMAIL, PASSWORD));

		mvc.perform(post("/api/auth/logout").header("Authorization", authorization)).andExpect(status().isNoContent());

		mvc.perform(get("/api/account").header("Authorization", authorization)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Çıkış, aynı hesabın diğer telefondaki oturumunu kapatmaz (FR-06)")
	void logoutKeepsOtherSessions() throws Exception {
		String firstPhone = "Bearer " + tokenOf(login(EMAIL, PASSWORD));
		String secondPhone = "Bearer " + tokenOf(login(EMAIL, PASSWORD));

		mvc.perform(post("/api/auth/logout").header("Authorization", firstPhone));

		mvc.perform(get("/api/account").header("Authorization", secondPhone)).andExpect(status().isOk());
	}

	// Yanlış bilgi

	@Test
	@DisplayName("Kayıtsız e-posta ile yanlış parolanın cevabı aynıdır (FR-07)")
	void doesNotRevealRegisteredEmails() throws Exception {
		ResultActions wrongPassword = login(EMAIL, WRONG_PASSWORD);
		ResultActions unknownEmail = login("olmayan@example.com", WRONG_PASSWORD);

		wrongPassword.andExpect(status().isUnprocessableContent());
		wrongPassword.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
		assertThat(bodyOf(unknownEmail)).isEqualTo(bodyOf(wrongPassword));
	}

	// İkinci parola 80 bayttır, yeni parolanın üst sınırını (72) aşar
	@ParameterizedTest
	@ValueSource(strings = {"x", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
	@DisplayName("Girişte parola kuralları aranmaz; kısa veya uzun parola yalnız yanlış sayılır (FR-03)")
	void doesNotCheckPasswordRules(String password) throws Exception {
		ResultActions response = login(EMAIL, password);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	// Giriş kilidi

	@Test
	@DisplayName("İlk 4 yanlış deneme hesabı kilitlemez, 5. yanlış deneme kilitler (FR-07)")
	void locksAfterFiveWrongAttempts() throws Exception {
		for (int attempt = 1; attempt <= 4; attempt++) {
			login(EMAIL, WRONG_PASSWORD).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
		}

		ResultActions fifthAttempt = login(EMAIL, WRONG_PASSWORD);

		fifthAttempt.andExpect(status().isUnprocessableContent());
		fifthAttempt.andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
	}

	@Test
	@DisplayName("Kilit sürerken doğru parolayla da girilemez (FR-07)")
	void rejectsRightPasswordWhileLocked() throws Exception {
		lockAccount();
		clock.advance(Duration.ofMinutes(14));

		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
	}

	@Test
	@DisplayName("15 dakika sonra kilit açılır (FR-07)")
	void opensLockAfterFifteenMinutes() throws Exception {
		lockAccount();
		clock.advance(Duration.ofMinutes(15));

		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kilit açıldıktan sonra yanlış denemeler baştan sayılır (FR-07)")
	void countsFromZeroAfterLock() throws Exception {
		lockAccount();
		clock.advance(Duration.ofMinutes(15));

		ResultActions response = login(EMAIL, WRONG_PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Doğru parola, yanlış deneme sayısını sıfırlar (FR-07)")
	void rightPasswordResetsAttempts() throws Exception {
		for (int attempt = 1; attempt <= 4; attempt++) {
			login(EMAIL, WRONG_PASSWORD);
		}
		login(EMAIL, PASSWORD);

		ResultActions response = login(EMAIL, WRONG_PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Aynı anda gelen 8 yanlış denemenin hiçbiri sayılmadan geçmez (FR-07)")
	void countsSimultaneousAttempts() throws Exception {
		Callable<String> wrongLogin = () -> codeOf(login(EMAIL, WRONG_PASSWORD));

		// 8 istek 8 ayrı thread'de aynı anda gönderilir
		List<String> codes = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			for (Future<String> result : executor.invokeAll(Collections.nCopies(8, wrongLogin))) {
				codes.add(result.get());
			}
		}

		// İlk 4'ü yanlış parola, 5. ve sonrakiler kilit cevabı alır
		assertThat(Collections.frequency(codes, "INVALID_CREDENTIALS")).isEqualTo(4);
		assertThat(Collections.frequency(codes, "ACCOUNT_LOCKED")).isEqualTo(4);
	}

	// Hesap durumu: neden yalnız parola doğruysa söylenir

	@ParameterizedTest
	@CsvSource({"UNVERIFIED, ACCOUNT_UNVERIFIED", "PASSIVE, ACCOUNT_PASSIVE"})
	@DisplayName("Doğrulanmamış veya pasif hesap giriş yapamaz, doğru parolada nedenini görür (FR-04)")
	void explainsClosedAccount(UserStatus status, String expectedCode) throws Exception {
		player.setStatus(status);
		userRepository.save(player);

		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value(expectedCode));
	}

	@ParameterizedTest
	@EnumSource(UserStatus.class)
	@DisplayName("Askıdaki hesaba, durumu ne olursa olsun askıda olduğu söylenir (FR-61)")
	void explainsSuspendedAccount(UserStatus status) throws Exception {
		player.setStatus(status);
		player.setSuspendedAt(Instant.now());
		userRepository.save(player);

		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	@ParameterizedTest
	@EnumSource(names = {"UNVERIFIED", "PASSIVE"})
	@DisplayName("Kapalı hesapta yanlış parola, hesabın durumunu belli etmez (FR-07)")
	void hidesStatusForWrongPassword(UserStatus status) throws Exception {
		player.setStatus(status);
		userRepository.save(player);

		ResultActions response = login(EMAIL, WRONG_PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Askıdaki hesapta yanlış parola, askıyı belli etmez (FR-07)")
	void hidesSuspensionForWrongPassword() throws Exception {
		player.setSuspendedAt(Instant.now());
		userRepository.save(player);

		ResultActions response = login(EMAIL, WRONG_PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	// Yardımcılar

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "%s"}
						""".formatted(email, password)));
	}

	private void lockAccount() throws Exception {
		for (int attempt = 1; attempt <= 5; attempt++) {
			login(EMAIL, WRONG_PASSWORD);
		}
	}

	private String bodyOf(ResultActions response) throws Exception {
		return response.andReturn().getResponse().getContentAsString();
	}

	private String codeOf(ResultActions response) throws Exception {
		return JsonPath.read(bodyOf(response), "$.code");
	}

	private String tokenOf(ResultActions response) throws Exception {
		return JsonPath.read(bodyOf(response), "$.token");
	}

}
