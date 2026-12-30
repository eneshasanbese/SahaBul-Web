package com.sahabul.integration.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Business;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.util.ArrayList;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class InvitationAcceptTest {

	private static final String EMAIL = "calisan@example.com";

	private static final String PHONE = "+905550000001";

	private static final String PASSWORD = "parola12";

	private static final String CODE = "012345";

	private static final String WRONG_CODE = "999999";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	@BeforeEach
	void saveBusiness() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		clock.reset();
		business = testBusinesses.create();
	}

	// Hesabı olmayan kişi

	@Test
	@DisplayName("Hesabı olmayan kişi davetteki adıyla çalışan olur, oturumu açılır ve takvimi görür (FR-67)")
	void createsEmployeeAccount() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		assertStep(EMAIL, "REGISTER");

		String response = accept(" Calisan@Example.com ", CODE, PHONE).andExpect(status().isOk())
				.andExpect(jsonPath("$.account.fullName").value("Davetli Kişi"))
				.andExpect(jsonPath("$.account.email").value(EMAIL))
				.andExpect(jsonPath("$.account.phone").value(PHONE))
				.andExpect(jsonPath("$.account.role").value("EMPLOYEE"))
				.andReturn().getResponse().getContentAsString();

		String token = JsonPath.read(response, "$.token");
		mvc.perform(MockMvcRequestBuilders.get("/api/business/calendar").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());
		login(EMAIL, PASSWORD).andExpect(status().isOk());
		assertThat(findUser(EMAIL).isReturnsToPlayer()).isFalse();
	}

	@Test
	@DisplayName("Kodun doğrulanması yer ayırmaz ve hesap açmaz (FR-67)")
	void verifyChangesNothing() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);

		assertStep(EMAIL, "REGISTER");
		assertStep(EMAIL, "REGISTER");

		assertThat(countAccepted()).isZero();
		assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
	}

	@Test
	@DisplayName("Hesabı olmayan kişi telefonsuz kabul edemez (FR-67)")
	void needsPhone() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);

		accept(EMAIL, CODE, null).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("phone"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Cep telefonu 5 ile başlar ve 10 hanedir."));

		assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
		assertThat(countAccepted()).isZero();
	}

	@Test
	@DisplayName("Başka hesapta kayıtlı telefonla kabul edilemez, davet açık kalır (FR-01)")
	void rejectsTakenPhone() throws Exception {
		String takenPhone = testUsers.create(UserRole.PLAYER).getPhone();
		testInvitations.invite(business, EMAIL, CODE);

		accept(EMAIL, CODE, takenPhone).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));

		assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kodun biçimi, parola ve telefon kuralları istekte denetlenir (FR-01, FR-03)")
	void validatesFields() throws Exception {
		assertInvalidField(verify(EMAIL, "12345"), "code");
		assertInvalidField(verify("bozuk", CODE), "email");
		assertInvalidField(accept(EMAIL, CODE, "05550000001"), "phone");
		assertInvalidField(mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept")
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"email": "%s", "code": "%s", "password": "kisa"}""".formatted(EMAIL, CODE))), "password");
		assertInvalidField(acceptAsPlayer(testUsers.create(UserRole.PLAYER), ""), "code");
	}

	@Test
	@DisplayName("Yarım kalmış kayıt çalışan hesabına döner, eski kayıt kodu geçersizdir (FR-67)")
	void replacesUnfinishedRegistration() throws Exception {
		mvc.perform(MockMvcRequestBuilders.post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"role": "OWNER", "fullName": "Eski Ad", "email": "%s", "phone": "+905550000009", "password": "eskiparola1"}"""
				.formatted(EMAIL))).andExpect(status().isOk());
		testInvitations.invite(business, EMAIL, CODE);

		assertStep(EMAIL, "REGISTER");
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());

		User user = findUser(EMAIL);
		assertThat(user.getRole()).isEqualTo(UserRole.EMPLOYEE);
		assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(user.getFullName()).isEqualTo("Davetli Kişi");
		assertThat(user.getPhone()).isEqualTo(PHONE);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM verification_codes", Integer.class)).isZero();
		mvc.perform(MockMvcRequestBuilders.post("/api/auth/register/verify").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "%s", "code": "%s", "password": "eskiparola1"}"""
						.formatted(EMAIL, mail.lastCodeFor(EMAIL))))
				.andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	@Test
	@DisplayName("Kabulü ikinci kez gönderen kişi \"zaten çalışıyorsun\" cevabını alır (FR-67)")
	void rejectsSecondAccept() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());

		assertThat(resultOf(accept(EMAIL, CODE, PHONE))).isEqualTo("422 ALREADY_WORKING");

		assertThat(countCurrentJobs(EMAIL)).isEqualTo(1);
	}

	// Oyuncu

	@Test
	@DisplayName("Oyuncu kendi koduyla çalışan olur; parolası değişmez, bütün oturumları kapanır (FR-67)")
	void acceptsAsPlayer() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		String otherPhoneLogin = testUsers.login(player);
		testInvitations.invite(business, player.getEmail(), CODE);

		acceptAsPlayer(player, CODE).andExpect(status().isNoContent());

		User employee = findUser(player.getEmail());
		assertThat(employee.getRole()).isEqualTo(UserRole.EMPLOYEE);
		assertThat(employee.isReturnsToPlayer()).isTrue();
		assertThat(employee.getPasswordHash()).isEqualTo(player.getPasswordHash());
		assertThat(employee.getFullName()).isEqualTo(player.getFullName());
		assertThat(employee.getPhone()).isEqualTo(player.getPhone());
		assertThat(countCurrentJobs(player.getEmail())).isEqualTo(1);
		mvc.perform(MockMvcRequestBuilders.get("/api/account").header("Authorization", otherPhoneLogin))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Oyuncu, giriş yapmadan kabul edemez; giriş yapması istenir (FR-67)")
	void asksPlayerToLogin() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		testInvitations.invite(business, player.getEmail(), CODE);

		assertStep(player.getEmail(), "LOGIN");
		assertThat(resultOf(accept(player.getEmail(), CODE, PHONE))).isEqualTo("422 LOGIN_REQUIRED");

		assertThat(findUser(player.getEmail()).getRole()).isEqualTo(UserRole.PLAYER);
		assertThat(countAccepted()).isZero();
	}

	@Test
	@DisplayName("Oyuncu başkasına gönderilen kodla çalışan olamaz (FR-67)")
	void rejectsCodeOfOtherPerson() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		testInvitations.invite(business, EMAIL, CODE);

		assertThat(resultOf(acceptAsPlayer(player, CODE))).isEqualTo("422 INVALID_CODE");

		assertThat(findUser(player.getEmail()).getRole()).isEqualTo(UserRole.PLAYER);
	}

	@Test
	@DisplayName("Oyuncu kabulünü yalnız giriş yapmış oyuncu kullanır (FR-10)")
	void allowsOnlyPlayers() throws Exception {
		for (User user : List.of(business.getOwner(), testBusinesses.hire(business), testUsers.create(UserRole.ADMIN))) {
			acceptAsPlayer(user, CODE).andExpect(status().isForbidden());
		}
		mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept-as-player")
				.contentType(MediaType.APPLICATION_JSON).content("{\"code\": \"012345\"}"))
				.andExpect(status().isUnauthorized());
	}

	// Kabul edemeyen hesaplar

	@ParameterizedTest
	@CsvSource({
			"OWNER, OWNER_CANNOT_JOIN, İşletme hesabı çalışan olamaz.",
			"ADMIN, ADMIN_CANNOT_JOIN, Yönetici hesabı çalışan olamaz.",
			"EMPLOYEE, ALREADY_WORKING, Zaten bir işletmede çalışıyorsun."})
	@DisplayName("Sahip, yönetici ve çalışan kabul edemez; nedenini yalnız kod doğruysa görür (FR-67)")
	void rejectsOtherRoles(UserRole role, String code, String detail) throws Exception {
		User user = testUsers.create(role);
		testInvitations.invite(business, user.getEmail(), CODE);

		assertThat(resultOf(verify(user.getEmail(), WRONG_CODE))).isEqualTo("422 INVALID_CODE");
		verify(user.getEmail(), CODE).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.detail").value(detail));
		assertThat(resultOf(accept(user.getEmail(), CODE, PHONE))).isEqualTo("422 " + code);

		assertThat(findUser(user.getEmail()).getRole()).isEqualTo(role);
		assertThat(countAccepted()).isZero();
	}

	@ParameterizedTest
	@CsvSource({"PLAYER, ACTIVE", "OWNER, ACTIVE", "EMPLOYEE, PASSIVE", "PLAYER, UNVERIFIED"})
	@DisplayName("Askıdaki hesap hangi durumda olursa olsun kabul edemez (FR-67)")
	void rejectsSuspendedAccount(UserRole role, UserStatus status) throws Exception {
		User user = testUsers.create(role);
		jdbc.update("UPDATE users SET status = ?, suspended_at = now() WHERE id = ?", status.name(), user.getId());
		testInvitations.invite(business, user.getEmail(), CODE);

		assertThat(resultOf(verify(user.getEmail(), WRONG_CODE))).isEqualTo("422 INVALID_CODE");
		assertThat(resultOf(verify(user.getEmail(), CODE))).isEqualTo("422 ACCOUNT_SUSPENDED");
		assertThat(resultOf(accept(user.getEmail(), CODE, PHONE))).isEqualTo("422 ACCOUNT_SUSPENDED");
	}

	@Test
	@DisplayName("Davet eden sahip askıdayken davet kabul edilemez, askı kalkınca edilir (FR-70)")
	void rejectsInvitationOfSuspendedOwner() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		Long ownerId = business.getOwner().getId();
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", ownerId);

		assertThat(resultOf(verify(EMAIL, CODE))).isEqualTo("422 INVITATION_UNAVAILABLE");
		assertThat(resultOf(accept(EMAIL, CODE, PHONE))).isEqualTo("422 INVITATION_UNAVAILABLE");

		jdbc.update("UPDATE users SET suspended_at = NULL WHERE id = ?", ownerId);
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Oyuncu askıya alınırken gelen kabul bekler, sonra reddedilir; hesap oyuncu ve askıda kalır (FR-67)")
	void waitsForSuspension() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		testInvitations.invite(business, player.getEmail(), CODE);

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", player.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> acceptAsPlayer(player, CODE));
				// Oyuncunun satırı kilitli olduğu sürece istek sonuçlanmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			assertThat(resultOf(response.get(10, TimeUnit.SECONDS))).isEqualTo("422 ACCOUNT_SUSPENDED");
		}
		User saved = findUser(player.getEmail());
		assertThat(saved.getRole()).isEqualTo(UserRole.PLAYER);
		assertThat(saved.getSuspendedAt()).isNotNull();
	}

	// Kontenjan ve birden çok davet

	@Test
	@DisplayName("Kontenjan dolunca kalan kodlar \"Kontenjan doldu\" cevabını alır (FR-66)")
	void rejectsWhenFull() throws Exception {
		Invitation invitation = testInvitations.add(business, 1);
		testInvitations.addPerson(invitation, "ilk@example.com", "111111");
		testInvitations.addPerson(invitation, EMAIL, CODE);
		accept("ilk@example.com", "111111", "+905550000002").andExpect(status().isOk());

		assertThat(resultOf(verify(EMAIL, CODE))).isEqualTo("409 INVITATION_FULL");
		accept(EMAIL, CODE, PHONE).andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("Kontenjan doldu."));

		assertThat(userRepository.existsByEmail(EMAIL)).isFalse();
	}

	@Test
	@DisplayName("Son yere aynı anda gelen üç kabulden yalnız biri geçer, diğer hesaplar değişmez (FR-66)")
	void givesLastPlaceToOne() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
			// Hangisinin önce işleneceği belli değildir; 6 ayrı davette denenir
			for (int i = 0; i < 6; i++) {
				User player = testUsers.create(UserRole.PLAYER);
				String first = "birinci" + i + "@example.com";
				String second = "ikinci" + i + "@example.com";
				Invitation invitation = testInvitations.add(business, 1);
				testInvitations.addPerson(invitation, first, "111111");
				testInvitations.addPerson(invitation, second, "222222");
				testInvitations.addPerson(invitation, player.getEmail(), "333333");
				String firstPhone = "+90555000010" + i;
				String secondPhone = "+90555000020" + i;

				List<Future<String>> responses = List.of(
						executor.submit(() -> resultOf(accept(first, "111111", firstPhone))),
						executor.submit(() -> resultOf(accept(second, "222222", secondPhone))),
						executor.submit(() -> resultOf(acceptAsPlayer(player, "333333"))));

				List<String> results = new ArrayList<>();
				for (Future<String> response : responses) {
					results.add(response.get(30, TimeUnit.SECONDS));
				}
				assertThat(results).filteredOn("409 INVITATION_FULL"::equals).hasSize(2);
				assertThat(countAccepted()).isEqualTo(i + 1);
				boolean playerWon = results.get(2).equals("204");
				assertThat(findUser(player.getEmail()).getRole())
						.isEqualTo(playerWon ? UserRole.EMPLOYEE : UserRole.PLAYER);
			}
		}
	}

	@Test
	@DisplayName("İki işletmeden davet alan kişinin iki kodu da çalışır; kodu girilen işletmeye girer (FR-67)")
	void findsInvitationByCode() throws Exception {
		Business otherBusiness = testBusinesses.create();
		testInvitations.invite(business, EMAIL, "111111");
		testInvitations.invite(otherBusiness, EMAIL, "222222");

		verify(EMAIL, "111111").andExpect(status().isOk());
		accept(EMAIL, "222222", PHONE).andExpect(status().isOk());

		Long businessId = jdbc.queryForObject("SELECT business_id FROM employees", Long.class);
		assertThat(businessId).isEqualTo(otherBusiness.getId());
	}

	@Test
	@DisplayName("Aynı anda gelen 5 yanlış deneme, kişinin bütün davetlerinde 5 sayılır (FR-13)")
	void countsSimultaneousWrongAttempts() throws Exception {
		testInvitations.invite(business, EMAIL, "111111");
		testInvitations.invite(testBusinesses.create(), EMAIL, "222222");

		try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
			List<Future<String>> responses = new ArrayList<>();
			for (int i = 0; i < 5; i++) {
				responses.add(executor.submit(() -> resultOf(verify(EMAIL, WRONG_CODE))));
			}
			for (Future<String> response : responses) {
				assertThat(response.get(30, TimeUnit.SECONDS)).isEqualTo("422 INVALID_CODE");
			}
		}

		assertThat(jdbc.queryForList("SELECT attempt_count FROM invitation_recipients", Integer.class))
				.containsExactly(5, 5);
		assertThat(resultOf(accept(EMAIL, "111111", PHONE))).isEqualTo("422 INVALID_CODE");
	}

	@Test
	@DisplayName("Aynı anda gelen kabul ve iptalden yalnız biri işlenir (FR-13)")
	void processesOneOfAcceptAndCancel() throws Exception {
		User owner = business.getOwner();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int i = 0; i < 6; i++) {
				String email = "kisi" + i + "@davet.example.com";
				String phone = "+90555000030" + i;
				InvitationRecipient person = testInvitations.invite(business, email, CODE);

				Future<String> accept = executor.submit(() -> resultOf(accept(email, CODE, phone)));
				Future<String> cancel = executor.submit(() -> resultOf(
						post(owner, "/api/business/invitation-recipients/" + person.getId() + "/cancel", "")));

				List<String> results = List.of(accept.get(30, TimeUnit.SECONDS), cancel.get(30, TimeUnit.SECONDS));
				assertThat(results).isIn(List.of("200", "409 INVITATION_CHANGED"), List.of("422 INVALID_CODE", "200"));
				assertThat(userRepository.existsByEmail(email)).isEqualTo(results.getFirst().equals("200"));
			}
		}
	}

	@Test
	@DisplayName("İki işletmenin davetini aynı anda kabul eden kişinin tek işi olur (FR-14)")
	void givesOneJob() throws Exception {
		Business otherBusiness = testBusinesses.create();
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int i = 0; i < 6; i++) {
				String email = "kisi" + i + "@davet.example.com";
				String phone = "+90555000030" + i;
				testInvitations.invite(business, email, "111111");
				testInvitations.invite(otherBusiness, email, "222222");

				Future<String> first = executor.submit(() -> resultOf(accept(email, "111111", phone)));
				Future<String> second = executor.submit(() -> resultOf(accept(email, "222222", phone)));

				assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
						.containsExactlyInAnyOrder("200", "422 ALREADY_WORKING");
				assertThat(countCurrentJobs(email)).isEqualTo(1);
			}
		}
	}

	// Yardımcılar

	private ResultActions verify(String email, String code) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"code\": \"%s\"}".formatted(email, code)));
	}

	/** {@code phone} null ise istekte telefon gönderilmez. */
	private ResultActions accept(String email, String code, String phone) throws Exception {
		String phoneField = phone == null ? "" : "\"phone\": \"" + phone + "\", ";
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"code\": \"%s\", %s\"password\": \"%s\"}"
						.formatted(email, code, phoneField, PASSWORD)));
	}

	private ResultActions acceptAsPlayer(User user, String code) throws Exception {
		return post(user, "/api/invitations/accept-as-player", "{\"code\": \"" + code + "\"}");
	}

	private ResultActions post(User user, String address, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions login(String email, String password) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)));
	}

	private void assertStep(String email, String nextStep) throws Exception {
		verify(email, CODE).andExpect(status().isOk()).andExpect(jsonPath("$.nextStep").value(nextStep));
	}

	private void assertInvalidField(ResultActions response, String field) throws Exception {
		response.andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value(field));
	}

	private User findUser(String email) {
		Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		return userRepository.findById(id).orElseThrow();
	}

	private int countAccepted() {
		return jdbc.queryForObject("SELECT count(accepted_at) FROM invitation_recipients", Integer.class);
	}

	private int countCurrentJobs(String email) {
		return jdbc.queryForObject("""
				SELECT count(*) FROM employees e JOIN users u ON u.id = e.user_id
				WHERE u.email = ? AND e.ended_at IS NULL""", Integer.class, email);
	}

	/** "200" veya hata kodu varsa "409 INVITATION_FULL" gibi. */
	private String resultOf(ResultActions response) throws Exception {
		int status = response.andReturn().getResponse().getStatus();
		if (status < 400) {
			return String.valueOf(status);
		}
		String body = response.andReturn().getResponse().getContentAsString();
		return status + " " + JsonPath.read(body, "$.code");
	}

}
