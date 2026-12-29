package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.FakeMailService.SentMail;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Sıfırlama üç istektir: kod istenir, kod kontrol edilir ("verify"), yeni parola yazılır ("confirm").
 * Kod arka planda gönderilir; testler e-postanın gelmesini {@code await()} ile bekler.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetTest {

	private static final String EMAIL = "oyuncu@example.com";

	private static final String OLD_PASSWORD = "parola12";

	private static final String NEW_PASSWORD = "yeniparola1";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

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
		mail.reset();
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		player.setEmail(EMAIL);
		player.setPasswordHash(passwordEncoder.encode(OLD_PASSWORD));
		userRepository.save(player);
	}

	// Kod isteme

	@Test
	@DisplayName("Kayıtlı, kayıtsız ve doğrulanmamış e-postanın cevabı aynıdır (FR-05)")
	void givesSameAnswerForEveryEmail() throws Exception {
		User unverified = saveUnverifiedUser();

		// 204: başarılı, gövdesiz cevap
		requestCode(EMAIL).andExpect(status().isNoContent()).andExpect(content().string(""));
		requestCode("olmayan@example.com").andExpect(status().isNoContent()).andExpect(content().string(""));
		requestCode(unverified.getEmail()).andExpect(status().isNoContent()).andExpect(content().string(""));
	}

	@Test
	@DisplayName("Kod yalnız e-postası doğrulanmış hesaba gönderilir (FR-05)")
	void sendsCodeOnlyToVerifiedAccount() throws Exception {
		User unverified = saveUnverifiedUser();

		requestCode("olmayan@example.com");
		requestCode(unverified.getEmail());
		requestCode(EMAIL);

		await().until(() -> mail.countFor(EMAIL) == 1);
		// Gönderim arka planda olduğu için yarım saniye daha izlenir
		await().during(Duration.ofMillis(500)).until(() -> mail.countFor(unverified.getEmail()) == 0);
		assertThat(mail.countFor("olmayan@example.com")).isZero();
	}

	@Test
	@DisplayName("Sıfırlama e-postasının konusu ve metni dokümandaki gibidir (FR-05)")
	void sendsExpectedMail() throws Exception {
		String code = requestAndReadCode();

		SentMail sentMail = mail.lastFor(EMAIL);
		assertThat(sentMail.subject()).isEqualTo("SahaBul parola sıfırlama kodun");
		assertThat(sentMail.text()).isEqualTo("""
				Merhaba,

				Parolanı sıfırlamak için kodun: %s

				Kod 10 dakika geçerlidir. Bunu sen istemediysen bu e-postayı dikkate alma; parolan değişmez."""
				.formatted(code));
	}

	@Test
	@DisplayName("60 saniye dolmadan ikinci kod gönderilmez, cevap yine aynıdır (FR-05)")
	void doesNotSendSecondCodeWithinWait() throws Exception {
		requestAndReadCode();

		requestCode(EMAIL).andExpect(status().isNoContent());

		await().during(Duration.ofMillis(500)).until(() -> mail.countFor(EMAIL) == 1);
	}

	@Test
	@DisplayName("Kod gönderilemese de cevap aynıdır (FR-05)")
	void hidesMailFailure() throws Exception {
		mail.setFailing(true);

		ResultActions response = requestCode(EMAIL);

		response.andExpect(status().isNoContent());
	}

	// Kodun kontrolü

	@Test
	@DisplayName("Yanlış kod reddedilir (FR-05)")
	void rejectsWrongCode() throws Exception {
		String code = requestAndReadCode();

		ResultActions response = verifyCode(wrongCode(code));

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kodu kontrol etmek onu tüketmez; ardından yeni parola yazılabilir (FR-05)")
	void verifyingKeepsCodeUsable() throws Exception {
		String code = requestAndReadCode();

		verifyCode(code).andExpect(status().isNoContent());

		confirm(code, NEW_PASSWORD).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("İki adımdaki yanlış denemeler birlikte sayılır; 5 yanlıştan sonra doğru kod da reddedilir (FR-05)")
	void countsWrongAttemptsTogether() throws Exception {
		String code = requestAndReadCode();
		for (int attempt = 1; attempt <= 3; attempt++) {
			verifyCode(wrongCode(code));
		}
		for (int attempt = 4; attempt <= 5; attempt++) {
			confirm(wrongCode(code), NEW_PASSWORD);
		}

		ResultActions response = confirm(code, NEW_PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kod ikinci kez kullanılamaz (FR-05)")
	void rejectsUsedCode() throws Exception {
		String code = requestAndReadCode();
		confirm(code, NEW_PASSWORD);

		ResultActions response = confirm(code, "baskaparola1");

		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Yeni parola da parola kurallarına uymalıdır (FR-03, FR-05)")
	void rejectsWeakNewPassword() throws Exception {
		String code = requestAndReadCode();

		ResultActions response = confirm(code, "kisa1");

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
	}

	// Parola değişince

	@Test
	@DisplayName("Sıfırlamadan sonra yeni parolayla girilir, eskisiyle girilemez (FR-05)")
	void changesPassword() throws Exception {
		confirm(requestAndReadCode(), NEW_PASSWORD);

		login(NEW_PASSWORD).andExpect(status().isOk());
		login(OLD_PASSWORD).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Sıfırlama, açık oturumların hepsini kapatır (FR-05)")
	void closesAllSessions() throws Exception {
		String firstSession = testUsers.login(player);
		String secondSession = testUsers.login(player);

		confirm(requestAndReadCode(), NEW_PASSWORD);

		mvc.perform(get("/api/account").header("Authorization", firstSession)).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/account").header("Authorization", secondSession)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Sıfırlama, başka kullanıcının oturumunu kapatmaz (FR-05)")
	void keepsSessionsOfOtherUsers() throws Exception {
		String otherSession = testUsers.login(testUsers.create(UserRole.PLAYER));

		confirm(requestAndReadCode(), NEW_PASSWORD);

		mvc.perform(get("/api/account").header("Authorization", otherSession)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Sıfırlama, giriş kilidini kaldırır (FR-07)")
	void removesLock() throws Exception {
		for (int attempt = 1; attempt <= 5; attempt++) {
			login("yanlis12");
		}

		confirm(requestAndReadCode(), NEW_PASSWORD);

		login(NEW_PASSWORD).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Sıfırlama pasif hesabı açmaz (FR-05)")
	void keepsPassiveAccountClosed() throws Exception {
		player.setStatus(UserStatus.PASSIVE);
		userRepository.save(player);

		confirm(requestAndReadCode(), NEW_PASSWORD).andExpect(status().isNoContent());

		login(NEW_PASSWORD).andExpect(jsonPath("$.code").value("ACCOUNT_PASSIVE"));
	}

	@Test
	@DisplayName("Sıfırlama askıyı kaldırmaz (FR-05)")
	void keepsSuspension() throws Exception {
		player.setSuspendedAt(Instant.now());
		userRepository.save(player);

		confirm(requestAndReadCode(), NEW_PASSWORD).andExpect(status().isNoContent());

		login(NEW_PASSWORD).andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	// Alan kuralları

	@ParameterizedTest
	@ValueSource(strings = {"", "12345", "1234567", "12a456"})
	@DisplayName("Kod 6 rakam değilse istek reddedilir (FR-05)")
	void rejectsMalformedCode(String code) throws Exception {
		ResultActions response = verifyCode(code);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("6 haneli kodu yaz."));
	}

	// Yardımcılar

	private ResultActions requestCode(String email) throws Exception {
		return send("/api/auth/password-reset", """
				{"email": "%s"}
				""".formatted(email));
	}

	/** Kod ister, e-postanın gelmesini bekler ve kodu okur. */
	private String requestAndReadCode() throws Exception {
		requestCode(EMAIL);
		await().until(() -> mail.countFor(EMAIL) == 1);
		return mail.lastCodeFor(EMAIL);
	}

	private ResultActions verifyCode(String code) throws Exception {
		return send("/api/auth/password-reset/verify", """
				{"email": "%s", "code": "%s"}
				""".formatted(EMAIL, code));
	}

	private ResultActions confirm(String code, String password) throws Exception {
		return send("/api/auth/password-reset/confirm", """
				{"email": "%s", "code": "%s", "password": "%s"}
				""".formatted(EMAIL, code, password));
	}

	private ResultActions login(String password) throws Exception {
		return send("/api/auth/login", """
				{"email": "%s", "password": "%s"}
				""".formatted(EMAIL, password));
	}

	private ResultActions send(String address, String body) throws Exception {
		return mvc.perform(post(address).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private User saveUnverifiedUser() {
		User user = testUsers.create(UserRole.PLAYER);
		user.setStatus(UserStatus.UNVERIFIED);
		return userRepository.save(user);
	}

	/** Verilen koddan farklı, 6 haneli bir kod. */
	private String wrongCode(String code) {
		return code.equals("111111") ? "222222" : "111111";
	}

}
