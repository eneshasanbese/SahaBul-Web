package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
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
import com.sahabul.support.FakeMailService.SentMail;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Kayıt iki istektir: "register" kodu e-postayla gönderir, "register/verify" kodu kontrol edip hesabı açar. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class RegistrationTest {

	private static final String EMAIL = "oyuncu@example.com";

	private static final String PHONE = "+905550000001";

	private static final String PASSWORD = "parola12";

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
	private JdbcTemplate jdbc;

	/** Her test boş veritabanıyla başlar; bu yüzden hepsi aynı e-posta ve telefonu kullanabilir. */
	@BeforeEach
	void reset() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		clock.reset();
	}

	// Başarılı kayıt

	@Test
	@DisplayName("Kayıt, e-postadaki kodla tamamlanır ve oturum açılır (FR-01, FR-04)")
	void completesRegistration() throws Exception {
		register(EMAIL, PHONE, PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.resendAfterSeconds").value(60));
		ResultActions verified = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		verified.andExpect(status().isOk());
		mvc.perform(get("/api/account").header("Authorization", "Bearer " + tokenOf(verified)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(EMAIL))
				.andExpect(jsonPath("$.phone").value(PHONE))
				.andExpect(jsonPath("$.role").value("PLAYER"));
	}

	@Test
	@DisplayName("E-posta küçük harfle, ad baştaki ve sondaki boşluklar olmadan saklanır (FR-01)")
	void normalizesEmailAndName() throws Exception {
		register("PLAYER", "  Örnek Oyuncu ", " Oyuncu@Example.COM ", PHONE, PASSWORD);
		ResultActions verified = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		verified.andExpect(jsonPath("$.account.email").value(EMAIL));
		verified.andExpect(jsonPath("$.account.fullName").value("Örnek Oyuncu"));
	}

	@Test
	@DisplayName("Kod e-postasının konusu ve metni dokümandaki gibidir (FR-04)")
	void sendsExpectedMail() throws Exception {
		register(EMAIL, PHONE, PASSWORD);

		SentMail sentMail = mail.lastFor(EMAIL);
		assertThat(sentMail.subject()).isEqualTo("SahaBul doğrulama kodun");
		assertThat(sentMail.text()).isEqualTo("""
				Merhaba,

				SahaBul kaydını tamamlamak için kodun: %s

				Kod 10 dakika geçerlidir. Bu kaydı sen yapmadıysan bu e-postayı dikkate alma."""
				.formatted(mail.lastCodeFor(EMAIL)));
	}

	// Kayıtlı e-posta ve telefon

	@Test
	@DisplayName("E-posta ve telefon doluysa iki hata tek cevapta döner, kod gönderilmez (FR-01)")
	void returnsBothConflicts() throws Exception {
		openAccount(EMAIL, PHONE, UserStatus.ACTIVE);

		ResultActions response = register(EMAIL, PHONE, PASSWORD);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(2)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Bu e-posta adresiyle kayıtlı bir hesap var."));
		response.andExpect(jsonPath("$.fieldErrors[1].field").value("phone"));
		response.andExpect(jsonPath("$.fieldErrors[1].message").value("Bu telefon numarası başka bir hesapta kayıtlı."));
		assertThat(mail.countFor(EMAIL)).isZero();
	}

	@Test
	@DisplayName("Yalnız telefon doluysa yalnız telefon hatası döner (FR-01)")
	void returnsPhoneConflict() throws Exception {
		openAccount("baska@example.com", PHONE, UserStatus.ACTIVE);

		ResultActions response = register(EMAIL, PHONE, PASSWORD);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
	}

	@Test
	@DisplayName("Askıdaki hesabın e-postasıyla yeniden kaydolunamaz (FR-01)")
	void rejectsSuspendedAccount() throws Exception {
		User suspended = openAccount(EMAIL, PHONE, UserStatus.PASSIVE);
		suspended.setSuspendedAt(Instant.now());
		userRepository.save(suspended);

		ResultActions response = register(EMAIL, "+905550000002", PASSWORD);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
	}

	@Test
	@DisplayName("Numara kod beklenirken başka hesapta doğrulanırsa kayıt tamamlanmaz (FR-01)")
	void checksPhoneAgainOnVerify() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		openAccount("baska@example.com", PHONE, UserStatus.ACTIVE);

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
	}

	@Test
	@DisplayName("Aynı telefonlu iki kayıt aynı anda doğrulanınca numarayı yalnız biri alır (FR-01)")
	void givesPhoneToOneOfTwoAccounts() throws Exception {
		String otherEmail = "baska@example.com";
		register(EMAIL, PHONE, PASSWORD);
		register(otherEmail, PHONE, PASSWORD);
		String code = mail.lastCodeFor(EMAIL);
		String otherCode = mail.lastCodeFor(otherEmail);

		// İki doğrulama isteği iki ayrı thread'de aynı anda gönderilir
		Callable<Integer> verifyFirst = () -> statusOf(verify(EMAIL, code, PASSWORD));
		Callable<Integer> verifySecond = () -> statusOf(verify(otherEmail, otherCode, PASSWORD));
		List<Integer> statuses = runTogether(List.of(verifyFirst, verifySecond));

		assertThat(statuses).containsExactlyInAnyOrder(200, 409);
	}

	@Test
	@DisplayName("Aynı e-postayla aynı anda gelen kayıtlarda tek kod gönderilir (FR-01)")
	void sendsOneCodeForSimultaneousRegistrations() throws Exception {
		Callable<Integer> registration = () -> statusOf(register(EMAIL, PHONE, PASSWORD));

		// Dört kayıt isteği dört ayrı thread'de aynı anda gönderilir
		List<Integer> statuses = runTogether(List.of(registration, registration, registration, registration));

		// İlk kaydı görenler 200, aynı anda yazmaya çalışanlar 409 alır
		assertThat(statuses).contains(200).isSubsetOf(200, 409);
		assertThat(mail.countFor(EMAIL)).isEqualTo(1);
	}

	// Yeniden kayıt ve 60 saniyelik bekleme

	@Test
	@DisplayName("60 saniye dolmadan yeniden kaydolunca bilgiler değişir, eldeki kod geçerli kalır (FR-01)")
	void replacesInfoWithoutNewCode() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		String code = mail.lastCodeFor(EMAIL);
		register("OWNER", "Yeni Ad", EMAIL, "+905550000002", "yeniparola1");

		ResultActions verified = verify(EMAIL, code, "yeniparola1");

		verified.andExpect(status().isOk());
		verified.andExpect(jsonPath("$.account.fullName").value("Yeni Ad"));
		verified.andExpect(jsonPath("$.account.phone").value("+905550000002"));
		verified.andExpect(jsonPath("$.account.role").value("OWNER"));
		assertThat(mail.countFor(EMAIL)).isEqualTo(1);
	}

	@Test
	@DisplayName("Bekleme sürerken yeniden kayıt, kalan saniyeyi döndürür (FR-04)")
	void returnsRemainingSeconds() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		clock.advance(Duration.ofSeconds(20));

		ResultActions response = register(EMAIL, PHONE, PASSWORD);

		// 60 - 20 = 40; test yavaş çalışırsa birkaç saniye eksik çıkabilir
		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.resendAfterSeconds", allOf(greaterThan(30), lessThanOrEqualTo(40))));
	}

	@Test
	@DisplayName("60 saniye dolunca yeni kod gönderilir ve eski kod geçersiz olur (FR-04)")
	void sendsNewCodeAfterWait() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		clock.advance(Duration.ofSeconds(61));

		ResultActions response = register(EMAIL, PHONE, PASSWORD);

		response.andExpect(jsonPath("$.resendAfterSeconds").value(60));
		assertThat(mail.countFor(EMAIL)).isEqualTo(2);
		verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD).andExpect(status().isOk());
	}

	@Test
	@DisplayName("E-posta gönderilemezse hata döner ve yeni kod için beklenmez (FR-04)")
	void allowsRetryWhenMailFails() throws Exception {
		mail.setFailing(true);
		ResultActions failed = register(EMAIL, PHONE, PASSWORD);
		mail.setFailing(false);
		ResultActions retried = register(EMAIL, PHONE, PASSWORD);

		failed.andExpect(status().isUnprocessableContent());
		failed.andExpect(jsonPath("$.code").value("EMAIL_NOT_SENT"));
		retried.andExpect(status().isOk());
		assertThat(mail.countFor(EMAIL)).isEqualTo(1);
	}

	// Kodun kontrolü

	@Test
	@DisplayName("5 yanlış denemeden sonra doğru kod da reddedilir (FR-04)")
	void rejectsCodeAfterFiveWrongAttempts() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		String code = mail.lastCodeFor(EMAIL);
		for (int attempt = 1; attempt <= 5; attempt++) {
			verify(EMAIL, wrongCode(code), PASSWORD);
		}

		ResultActions response = verify(EMAIL, code, PASSWORD);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("4 yanlış denemeden sonra doğru kod kabul edilir (FR-04)")
	void acceptsCodeAfterFourWrongAttempts() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		String code = mail.lastCodeFor(EMAIL);
		for (int attempt = 1; attempt <= 4; attempt++) {
			verify(EMAIL, wrongCode(code), PASSWORD);
		}

		ResultActions response = verify(EMAIL, code, PASSWORD);

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Yeni kod, yanlış deneme sayısını sıfırlar (FR-04)")
	void newCodeResetsAttempts() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		String oldCode = mail.lastCodeFor(EMAIL);
		for (int attempt = 1; attempt <= 5; attempt++) {
			verify(EMAIL, wrongCode(oldCode), PASSWORD);
		}
		clock.advance(Duration.ofSeconds(61));
		register(EMAIL, PHONE, PASSWORD);

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("10 dakikası dolan kod reddedilir (FR-04)")
	void rejectsExpiredCode() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		clock.advance(Duration.ofMinutes(10));

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("9. dakikada kod hâlâ geçerlidir (FR-04)")
	void acceptsCodeBeforeExpiry() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		clock.advance(Duration.ofMinutes(9));

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kod doğru ama parola kayıttakinden farklıysa hesap açılmaz (FR-04)")
	void rejectsDifferentPassword() throws Exception {
		register(EMAIL, PHONE, PASSWORD);

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), "baskaparola1");

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kullanılmış kod ikinci kez kabul edilmez (FR-04)")
	void rejectsUsedCode() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		String code = mail.lastCodeFor(EMAIL);
		verify(EMAIL, code, PASSWORD);

		ResultActions response = verify(EMAIL, code, PASSWORD);

		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kod beklenirken askıya alınan hesap, doğru kodla da açılmaz (FR-04, FR-61)")
	void rejectsCodeOfSuspendedAccount() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		User user = findUser(EMAIL);
		user.setSuspendedAt(Instant.now());
		userRepository.save(user);

		ResultActions response = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kayıt tamamlanınca giriş kilidi kalkar (FR-04, FR-07)")
	void verifyingRemovesLock() throws Exception {
		register(EMAIL, PHONE, PASSWORD);
		for (int attempt = 1; attempt <= 5; attempt++) {
			login(EMAIL, "yanlis12");
		}
		verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		ResultActions response = login(EMAIL, PASSWORD);

		response.andExpect(status().isOk());
	}

	// Pasif hesap: işletmeden çıkarılmış çalışan

	@Test
	@DisplayName("Pasif hesabın bilgileri kod doğrulanana kadar değişmez (FR-01)")
	void keepsPassiveAccountUntilVerified() throws Exception {
		openAccount(EMAIL, PHONE, UserStatus.PASSIVE);

		register("OWNER", "Yeni Ad", EMAIL, "+905550000002", "yeniparola1").andExpect(status().isOk());

		User user = findUser(EMAIL);
		assertThat(user.getStatus()).isEqualTo(UserStatus.PASSIVE);
		assertThat(user.getFullName()).isEqualTo("Eski Ad");
		assertThat(user.getPhone()).isEqualTo(PHONE);
		assertThat(user.getRole()).isEqualTo(UserRole.EMPLOYEE);
	}

	@Test
	@DisplayName("Pasif hesap, kod doğrulanınca yeni bilgilerle ve rolle açılır (FR-01)")
	void reopensPassiveAccount() throws Exception {
		User passive = openAccount(EMAIL, PHONE, UserStatus.PASSIVE);
		register("OWNER", "Yeni Ad", EMAIL, "+905550000002", "yeniparola1");

		ResultActions verified = verify(EMAIL, mail.lastCodeFor(EMAIL), "yeniparola1");

		verified.andExpect(status().isOk());
		User user = findUser(EMAIL);
		assertThat(user.getId()).isEqualTo(passive.getId());
		assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(user.getFullName()).isEqualTo("Yeni Ad");
		assertThat(user.getPhone()).isEqualTo("+905550000002");
		assertThat(user.getRole()).isEqualTo(UserRole.OWNER);
	}

	@Test
	@DisplayName("Pasif hesabın sahibi eski telefonuyla yeniden kaydolabilir (FR-01)")
	void passiveAccountKeepsItsPhone() throws Exception {
		openAccount(EMAIL, PHONE, UserStatus.PASSIVE);
		register(EMAIL, PHONE, PASSWORD).andExpect(status().isOk());

		ResultActions verified = verify(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD);

		verified.andExpect(status().isOk());
	}

	// Alan kuralları

	@ParameterizedTest
	@ValueSource(strings = {"ADMIN", "EMPLOYEE"})
	@DisplayName("Kayıtla yönetici veya çalışan hesabı açılamaz (FR-02)")
	void rejectsOtherRoles(String role) throws Exception {
		ResultActions response = register(role, "Örnek Kişi", EMAIL, PHONE, PASSWORD);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("role"));
	}

	@Test
	@DisplayName("73 baytlık parola, çok uzun olduğu söylenerek reddedilir (FR-03)")
	void rejectsTooLongPassword() throws Exception {
		String password = "a1" + "b".repeat(71);

		ResultActions response = register(EMAIL, PHONE, password);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Parola çok uzun."));
	}

	@Test
	@DisplayName("Boş formda her zorunlu alan için bir hata döner (FR-01)")
	void returnsErrorForEveryField() throws Exception {
		ResultActions response = mvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors", hasSize(5)));
	}

	// Yardımcılar

	private ResultActions register(String email, String phone, String password) throws Exception {
		return register("PLAYER", "Örnek Oyuncu", email, phone, password);
	}

	private ResultActions register(String role, String fullName, String email, String phone, String password)
			throws Exception {
		return mvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"role": "%s", "fullName": "%s", "email": "%s", "phone": "%s", "password": "%s"}
						""".formatted(role, fullName, email, phone, password)));
	}

	private ResultActions verify(String email, String code, String password) throws Exception {
		return mvc.perform(post("/api/auth/register/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "code": "%s", "password": "%s"}
						""".formatted(email, code, password)));
	}

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "%s"}
						""".formatted(email, password)));
	}

	/** Verilen durumda, kayıtlı bir çalışan hesabı hazırlar. */
	private User openAccount(String email, String phone, UserStatus status) {
		User user = testUsers.create(UserRole.EMPLOYEE);
		user.setFullName("Eski Ad");
		user.setEmail(email);
		user.setPhone(phone);
		user.setStatus(status);
		return userRepository.save(user);
	}

	private User findUser(String email) {
		for (User user : userRepository.findAll()) {
			if (user.getEmail().equals(email)) {
				return user;
			}
		}
		return null;
	}

	/** Verilen koddan farklı, 6 haneli bir kod. */
	private String wrongCode(String code) {
		return code.equals("111111") ? "222222" : "111111";
	}

	private String tokenOf(ResultActions response) throws Exception {
		return JsonPath.read(response.andReturn().getResponse().getContentAsString(), "$.token");
	}

	private int statusOf(ResultActions response) {
		return response.andReturn().getResponse().getStatus();
	}

	/** Her isteği ayrı bir thread'de çalıştırır, hepsinin cevap kodunu döndürür. */
	private List<Integer> runTogether(List<Callable<Integer>> requests) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(requests.size())) {
			List<Future<Integer>> results = executor.invokeAll(requests);
			return results.stream().map(Future::resultNow).toList();
		}
	}

}
