package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Instant;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class AccountTest {

	private static final String PASSWORD = "parola12";

	private static final String NEW_PASSWORD = "yeniparola1";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BusinessRepository businessRepository;

	@Autowired
	private DistrictRepository districtRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private User player;

	private String authorization;

	/** Her test boş veritabanıyla ve oturumu açık tek oyuncuyla başlar. */
	@BeforeEach
	void savePlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		player.setPasswordHash(passwordEncoder.encode(PASSWORD));
		userRepository.save(player);
		authorization = testUsers.login(player);
	}

	// Hesap bilgileri

	@Test
	@DisplayName("Kullanıcı kendi hesap bilgilerini görür (FR-08)")
	void returnsAccount() throws Exception {
		ResultActions response = mvc.perform(get("/api/account").header("Authorization", authorization));

		// STRICT: parola özeti gibi fazladan bir alan gelirse test başarısız olur
		response.andExpect(status().isOk());
		response.andExpect(content().json("""
				{
				  "fullName": "%s",
				  "email": "%s",
				  "phone": "%s",
				  "role": "PLAYER",
				  "businessApproved": false
				}
				""".formatted(player.getFullName(), player.getEmail(), player.getPhone()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Yöneticinin telefonu yoktur (FR-08)")
	void returnsAdminWithoutPhone() throws Exception {
		User admin = testUsers.create(UserRole.ADMIN);
		String adminAuthorization = testUsers.login(admin);

		ResultActions response = mvc.perform(get("/api/account").header("Authorization", adminAuthorization));

		response.andExpect(jsonPath("$.role").value("ADMIN"));
		response.andExpect(jsonPath("$.phone").isEmpty());
	}

	@ParameterizedTest
	@CsvSource({"PENDING, false", "APPROVED, true"})
	@DisplayName("İşletmenin onaylı olduğu, yalnız başvuru onaylanınca bildirilir (FR-10)")
	void tellsWhetherBusinessIsApproved(BusinessStatus businessStatus, boolean expected) throws Exception {
		User owner = testUsers.create(UserRole.OWNER);
		saveBusiness(owner, businessStatus);
		String ownerAuthorization = testUsers.login(owner);

		ResultActions response = mvc.perform(get("/api/account").header("Authorization", ownerAuthorization));

		response.andExpect(jsonPath("$.businessApproved").value(expected));
	}

	// Ad ve telefon

	@Test
	@DisplayName("Ad değişir, baştaki ve sondaki boşluklar atılır (FR-08)")
	void changesName() throws Exception {
		ResultActions response = change("name", """
				{"fullName": " Yeni Ad "}
				""");

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.fullName").value("Yeni Ad"));
		assertThat(savedPlayer().getFullName()).isEqualTo("Yeni Ad");
	}

	@Test
	@DisplayName("100 karakterden uzun ad reddedilir (FR-08)")
	void rejectsLongName() throws Exception {
		ResultActions response = change("name", """
				{"fullName": "%s"}
				""".formatted("a".repeat(101)));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Ad en çok 100 karakter olabilir."));
	}

	@Test
	@DisplayName("Telefon değişir (FR-08)")
	void changesPhone() throws Exception {
		ResultActions response = change("phone", """
				{"phone": "+905559999999"}
				""");

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.phone").value("+905559999999"));
		assertThat(savedPlayer().getPhone()).isEqualTo("+905559999999");
	}

	@Test
	@DisplayName("Başka hesabın telefonu alınamaz (FR-08)")
	void rejectsPhoneOfOtherAccount() throws Exception {
		User otherPlayer = testUsers.create(UserRole.PLAYER);

		ResultActions response = change("phone", """
				{"phone": "%s"}
				""".formatted(otherPlayer.getPhone()));

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
	}

	@Test
	@DisplayName("Kullanıcı kendi telefonunu yeniden kaydedebilir (FR-08)")
	void acceptsOwnPhone() throws Exception {
		ResultActions response = change("phone", """
				{"phone": "%s"}
				""".formatted(player.getPhone()));

		response.andExpect(status().isOk());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			name  | {"fullName": "Yeni Ad"}
			phone | {"phone": "+905559999999"}
			""")
	@DisplayName("Yönetici adını ve telefonunu değiştiremez (FR-08, FR-10)")
	void rejectsAdminChanges(String field, String body) throws Exception {
		authorization = testUsers.login(testUsers.create(UserRole.ADMIN));

		ResultActions response = change(field, body);

		response.andExpect(status().isForbidden());
	}

	// Parola

	@Test
	@DisplayName("Parola değişince yeni parolayla giriş yapılır (FR-08)")
	void changesPassword() throws Exception {
		changePassword(PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

		mvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "password": "%s"}
						""".formatted(player.getEmail(), NEW_PASSWORD)))
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Mevcut parola yanlışsa parola değişmez (FR-08)")
	void rejectsWrongCurrentPassword() throws Exception {
		ResultActions response = changePassword("yanlis12", NEW_PASSWORD);

		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("WRONG_CURRENT_PASSWORD"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("currentPassword"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Mevcut parola yanlış."));
		assertThat(savedPlayer().getPasswordHash()).isEqualTo(player.getPasswordHash());
	}

	@Test
	@DisplayName("Mevcut paroladaki yanlış deneme giriş kilidine sayılmaz (FR-07)")
	void doesNotCountWrongCurrentPassword() throws Exception {
		changePassword("yanlis12", NEW_PASSWORD);

		assertThat(savedPlayer().getFailedLoginCount()).isZero();
	}

	@Test
	@DisplayName("Parola değişince diğer oturumlar açık kalır (FR-08)")
	void keepsOtherSessions() throws Exception {
		String otherSession = testUsers.login(player);

		changePassword(PASSWORD, NEW_PASSWORD);

		mvc.perform(get("/api/account").header("Authorization", otherSession)).andExpect(status().isOk());
	}

	// Aynı anda gelen askı

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			name     | {"fullName": "Yeni Ad"}
			phone    | {"phone": "+905559999999"}
			password | {"currentPassword": "parola12", "newPassword": "yeniparola1"}
			""")
	@DisplayName("Bilgi değişikliği, o sırada verilen askıyı silmez (FR-08, FR-61)")
	void keepsSimultaneousSuspension(String field, String body) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// Transaction bitene kadar kullanıcının satırı kilitli kalır
			Future<ResultActions> request = transactions.execute(transaction -> {
				jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> change(field, body));
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			request.get(10, TimeUnit.SECONDS).andExpect(status().is2xxSuccessful());
		}

		assertThat(savedPlayer().getSuspendedAt()).isNotNull();
	}

	// Yardımcılar

	private ResultActions change(String field, String body) throws Exception {
		return mvc.perform(put("/api/account/" + field)
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions changePassword(String currentPassword, String newPassword) throws Exception {
		return change("password", """
				{"currentPassword": "%s", "newPassword": "%s"}
				""".formatted(currentPassword, newPassword));
	}

	private User savedPlayer() {
		return userRepository.findById(player.getId()).orElseThrow();
	}

	private void saveBusiness(User owner, BusinessStatus businessStatus) {
		Business business = new Business();
		business.setOwner(owner);
		business.setDistrict(districtRepository.findAll().getFirst());
		business.setName("Örnek Halı Saha");
		business.setPhone("+902160000000");
		business.setAddress("Örnek Mahallesi 1");
		business.setTaxNumber("1234567890");
		business.setStatus(businessStatus);
		business.setSubmittedAt(Instant.now());
		// Karar tarihi yalnız sonuçlanan başvuruda doludur
		if (businessStatus != BusinessStatus.PENDING) {
			business.setDecidedAt(Instant.now());
		}
		businessRepository.save(business);
	}

}
