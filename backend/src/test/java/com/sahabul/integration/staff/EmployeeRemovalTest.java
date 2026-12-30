package com.sahabul.integration.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Invitation;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeRemovalTest {

	private static final String EMAIL = "calisan@example.com";

	private static final String PHONE = "+905550000001";

	private static final String PASSWORD = "parola12";

	private static final String CODE = "012345";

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
	private JdbcTemplate jdbc;

	private Business business;

	@BeforeEach
	void saveBusiness() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		clock.reset();
		business = testBusinesses.create();
	}

	@Test
	@DisplayName("Çıkarılan çalışan listeden düşer ve açık oturumuyla gelen ilk istek 401 alır (FR-14)")
	void closesSessions() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		String login = acceptAndLogin(EMAIL, CODE);

		remove(business, EMAIL).andExpect(status().isOk()).andExpect(jsonPath("$.employees", hasSize(0)));

		mvc.perform(MockMvcRequestBuilders.get("/api/business/calendar").header("Authorization", login))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Davetle açılmış hesap çıkarılınca pasif olur ve giriş yapamaz (FR-14)")
	void makesAccountPassive() throws Exception {
		hireByInvitation();

		remove(business, EMAIL).andExpect(status().isOk());

		assertThat(findUser(EMAIL).getStatus()).isEqualTo(UserStatus.PASSIVE);
		login(EMAIL, PASSWORD).andExpect(jsonPath("$.code").value("ACCOUNT_PASSIVE"));
	}

	@Test
	@DisplayName("Çıkarılanın yeri eski davetle dolmaz: kodu çalışmaz, davet dolu kalır (FR-14)")
	void keepsPlaceTaken() throws Exception {
		Invitation invitation = testInvitations.add(business, 1);
		testInvitations.addPerson(invitation, EMAIL, CODE);
		testInvitations.addPerson(invitation, "diger@example.com", "222222");
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());

		remove(business, EMAIL).andExpect(jsonPath("$.invitations[0].status").value("FULL"))
				.andExpect(jsonPath("$.invitations[0].acceptedCount").value(1))
				.andExpect(jsonPath("$.invitations[0].recipients[0].status").value("ACCEPTED"));

		verify(EMAIL, CODE).andExpect(jsonPath("$.code").value("INVALID_CODE"));
		verify("diger@example.com", "222222").andExpect(jsonPath("$.code").value("INVITATION_FULL"));
	}

	@Test
	@DisplayName("Pasif hesap yeni davette yalnız parolasını belirler; adı ve telefonu değişmez (FR-67)")
	void reopensPassiveAccount() throws Exception {
		hireByInvitation();
		User before = findUser(EMAIL);
		remove(business, EMAIL);
		jdbc.update("UPDATE users SET full_name = 'Asıl Ad' WHERE id = ?", before.getId());
		testInvitations.invite(testBusinesses.create(), EMAIL, "222222");

		verify(EMAIL, "222222").andExpect(jsonPath("$.nextStep").value("SET_PASSWORD"));
		// Gönderilen telefona bakılmaz
		accept(EMAIL, "222222", "+905550000008", "yeniparola1").andExpect(status().isOk())
				.andExpect(jsonPath("$.account.fullName").value("Asıl Ad"))
				.andExpect(jsonPath("$.account.phone").value(PHONE))
				.andExpect(jsonPath("$.account.role").value("EMPLOYEE"));

		assertThat(findUser(EMAIL).getId()).isEqualTo(before.getId());
		login(EMAIL, "yeniparola1").andExpect(status().isOk());
		login(EMAIL, PASSWORD).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Önceki işletmenin ikinci çıkarma isteği, kişinin yeni işini etkilemez (FR-14)")
	void repeatsRemovalSafely() throws Exception {
		hireByInvitation();
		Long oldJobId = currentJobId(EMAIL);
		remove(business, EMAIL).andExpect(status().isOk());
		testInvitations.invite(testBusinesses.create(), EMAIL, "222222");
		String login = acceptAndLogin(EMAIL, "222222");
		Object endedAt = endOf(oldJobId);

		remove(business, oldJobId).andExpect(status().isOk());

		assertThat(findUser(EMAIL).getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(endOf(oldJobId)).isEqualTo(endedAt);
		mvc.perform(MockMvcRequestBuilders.get("/api/business/calendar").header("Authorization", login))
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Oyuncudan gelen çalışan çıkarılınca oturumu kapanır, eski rezervasyonlarıyla oyuncuya döner (FR-14)")
	void returnsToPlayer() throws Exception {
		// Yorumlu maç geçmiştedir; davetin kabulünü engellemez
		Booking oldBooking = testBusinesses.addReview(testBusinesses.addPublishedPitch(business), 5).getBooking();
		User player = oldBooking.getPlayer();
		testInvitations.invite(business, player.getEmail(), CODE);
		acceptAsPlayer(player, CODE).andExpect(status().isNoContent());
		String employeeLogin = testUsers.login(player);

		remove(business, player.getEmail()).andExpect(status().isOk());

		// Çalışanken açtığı oturum, oyuncuya döndüğünde de kullanılamaz
		mvc.perform(MockMvcRequestBuilders.get("/api/account").header("Authorization", employeeLogin))
				.andExpect(status().isUnauthorized());
		User returned = findUser(player.getEmail());
		assertThat(returned.getRole()).isEqualTo(UserRole.PLAYER);
		assertThat(returned.getStatus()).isEqualTo(UserStatus.ACTIVE);
		mvc.perform(MockMvcRequestBuilders.get("/api/bookings?tab=PAST")
				.header("Authorization", testUsers.login(returned)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].id").value(oldBooking.getId()));
	}

	@Test
	@DisplayName("Pasifken oyuncu olarak kaydolan hesap yeniden çalışan olup çıkarılınca oyuncuya döner (FR-14)")
	void returnsToPlayerAfterRegistration() throws Exception {
		hireByInvitation();
		remove(business, EMAIL);
		registerAsPlayer();
		testInvitations.invite(business, EMAIL, "222222");
		acceptAsPlayer(findUser(EMAIL), "222222").andExpect(status().isNoContent());

		remove(business, EMAIL).andExpect(status().isOk());

		assertThat(findUser(EMAIL).getRole()).isEqualTo(UserRole.PLAYER);
		assertThat(findUser(EMAIL).getStatus()).isEqualTo(UserStatus.ACTIVE);
	}

	// Yardımcılar

	private void hireByInvitation() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());
	}

	/** Daveti kabul eder; açılan oturumun Authorization değerini döndürür. */
	private String acceptAndLogin(String email, String code) throws Exception {
		String response = accept(email, code, PHONE).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		return "Bearer " + JsonPath.read(response, "$.token");
	}

	private void registerAsPlayer() throws Exception {
		mvc.perform(MockMvcRequestBuilders.post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"role": "PLAYER", "fullName": "Yeni Oyuncu", "email": "%s", "phone": "%s", "password": "%s"}"""
				.formatted(EMAIL, PHONE, PASSWORD))).andExpect(status().isOk());
		mvc.perform(MockMvcRequestBuilders.post("/api/auth/register/verify").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"code\": \"%s\", \"password\": \"%s\"}"
						.formatted(EMAIL, mail.lastCodeFor(EMAIL), PASSWORD)))
				.andExpect(status().isOk());
	}

	private ResultActions remove(Business business, String email) throws Exception {
		return remove(business, currentJobId(email));
	}

	private ResultActions remove(Business business, Long employeeId) throws Exception {
		return post(business.getOwner(), "/api/business/employees/" + employeeId + "/remove", "");
	}

	private ResultActions verify(String email, String code) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"code\": \"%s\"}".formatted(email, code)));
	}

	private ResultActions accept(String email, String code, String phone) throws Exception {
		return accept(email, code, phone, PASSWORD);
	}

	private ResultActions accept(String email, String code, String phone, String password) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept")
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"email": "%s", "code": "%s", "phone": "%s", "password": "%s"}"""
						.formatted(email, code, phone, password)));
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

	private User findUser(String email) {
		Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		return userRepository.findById(id).orElseThrow();
	}

	private Long currentJobId(String email) {
		return jdbc.queryForObject("""
				SELECT e.id FROM employees e JOIN users u ON u.id = e.user_id
				WHERE u.email = ? AND e.ended_at IS NULL""", Long.class, email);
	}

	private Object endOf(Long employeeId) {
		return jdbc.queryForObject("SELECT ended_at FROM employees WHERE id = ?", Object.class, employeeId);
	}

}
