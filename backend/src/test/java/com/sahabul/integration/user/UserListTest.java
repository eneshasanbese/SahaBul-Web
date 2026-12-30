package com.sahabul.integration.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class})
@SpringBootTest
@AutoConfigureMockMvc
class UserListTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private User admin;

	private String adminLogin;

	@BeforeEach
	void saveAdmin() {
		jdbc.execute("TRUNCATE users CASCADE");
		admin = testUsers.create(UserRole.ADMIN);
		adminLogin = testUsers.login(admin);
	}

	// Sıra ve sayfa

	@Test
	@DisplayName("Kullanıcılar Türk alfabesine göre sıralanır (FR-61)")
	void sortsByTurkishAlphabet() throws Exception {
		addUsers("Şule", "İnci", "Cem", "Su", "Irmak", "Çınar");

		list("").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].fullName", contains("Cem", "Çınar", "Irmak", "İnci", "Su", "Şule")));
	}

	@Test
	@DisplayName("Aynı adlı kullanıcılar kayıt sırasıyla gelir; ikişerli sayfalarda kimse yinelenmez (FR-61)")
	void pagesWithoutRepeating() throws Exception {
		Long first = addUser("Cem", "cem1@example.com").getId();
		Long second = addUser("Cem", "cem2@example.com").getId();
		Long third = addUser("Cem", "cem3@example.com").getId();

		page(0).andExpect(jsonPath("$.items[*].id", contains(first.intValue(), second.intValue())))
				.andExpect(jsonPath("$.totalItems").value(3));
		page(1).andExpect(jsonPath("$.items[*].id", contains(third.intValue())))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Sayfa boyutu 50'yi aşamaz (FR-61)")
	void limitsPageSize() throws Exception {
		mvc.perform(get("/api/admin/users?size=51").header("Authorization", adminLogin))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// Arama

	@ParameterizedTest
	@ValueSource(strings = {"ırmak", "IRMAK", "rma"})
	@DisplayName("Ad, büyük-küçük harfe bakılmadan herhangi bir yerinden bulunur (FR-22, FR-61)")
	void findsByName(String search) throws Exception {
		addUsers("Irmak", "İnci");

		list(search).andExpect(jsonPath("$.items[*].fullName", contains("Irmak")));
	}

	@Test
	@DisplayName("Adda \"i\" ile \"ı\" ayrı harflerdir (FR-22, FR-61)")
	void separatesDottedLetter() throws Exception {
		addUsers("Irmak");

		list("irmak").andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	@DisplayName("Aranan metnin başındaki ve sonundaki boşluk atılır; yalnız boşluk yazılınca hepsi gelir (FR-22, FR-61)")
	void stripsSearch() throws Exception {
		addUsers("Irmak", "İnci");

		list("  İNCİ ").andExpect(jsonPath("$.items[*].fullName", contains("İnci")));
		list("   ").andExpect(jsonPath("$.items", hasSize(2)));
	}

	@Test
	@DisplayName("Yüzde ve alt çizgi joker sayılmaz, yalnız adında geçeni bulur (FR-61)")
	void searchesSpecialCharacters() throws Exception {
		addUsers("Cem", "Yüzde % Ad", "Alt _ Ad");

		list("%").andExpect(jsonPath("$.items[*].fullName", contains("Yüzde % Ad")));
		list("_").andExpect(jsonPath("$.items[*].fullName", contains("Alt _ Ad")));
	}

	@ParameterizedTest
	@ValueSource(strings = {"ilgaz", "ILGAZ", "İLGAZ", "ilgaz@example"})
	@DisplayName("E-postada aranırken büyük \"I\" harfi \"i\" sayılır (FR-61)")
	void findsByEmail(String search) throws Exception {
		addUser("Cem", "ilgaz@example.com");
		addUser("Su", "su@example.com");

		list(search).andExpect(jsonPath("$.items[*].fullName", contains("Cem")));
	}

	@Test
	@DisplayName("E-postada aranırken yazılan \"ı\" harfi \"i\" sayılmaz (FR-61)")
	void separatesDottedLetterInEmail() throws Exception {
		addUser("Cem", "ilgaz@example.com");

		list("ılgaz").andExpect(jsonPath("$.items", hasSize(0)));
	}

	// Alanlar

	@Test
	@DisplayName("Satırda ad, e-posta, rol, durum ve askı zamanı yazar; telefon yazmaz (FR-61)")
	void showsFields() throws Exception {
		User user = addUser("Cem", "cem@example.com");
		user.setRole(UserRole.EMPLOYEE);
		user.setStatus(UserStatus.PASSIVE);
		userRepository.save(user);
		jdbc.update("UPDATE users SET suspended_at = '2026-12-27T14:10:48Z' WHERE id = ?", user.getId());

		String response = list("").andExpect(jsonPath("$.items[0].id").value(user.getId()))
				.andExpect(jsonPath("$.items[0].fullName").value("Cem"))
				.andExpect(jsonPath("$.items[0].email").value("cem@example.com"))
				.andExpect(jsonPath("$.items[0].role").value("EMPLOYEE"))
				.andExpect(jsonPath("$.items[0].status").value("PASSIVE"))
				.andExpect(jsonPath("$.items[0].suspendedAt").value("2026-12-27T14:10:48Z"))
				.andExpect(jsonPath("$.items[0].businessApproved").value(false))
				.andReturn().getResponse().getContentAsString();

		assertThat(response).doesNotContain("phone", user.getPhone(), "password");
	}

	@Test
	@DisplayName("Askıda olmayan kullanıcının askı zamanı boştur (FR-61)")
	void showsNoSuspension() throws Exception {
		addUsers("Cem");

		list("").andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
				.andExpect(jsonPath("$.items[0].suspendedAt").isEmpty());
	}

	@ParameterizedTest
	@EnumSource(BusinessStatus.class)
	@DisplayName("Yalnız işletmesi onaylı olan sahip, onaylı işletme sahibi görünür (FR-61)")
	void showsBusinessApproval(BusinessStatus businessStatus) throws Exception {
		testBusinesses.create(businessStatus);

		list("").andExpect(jsonPath("$.items[0].role").value("OWNER"))
				.andExpect(jsonPath("$.items[0].businessApproved").value(businessStatus == BusinessStatus.APPROVED));
	}

	// Yönetici

	@Test
	@DisplayName("Yönetici adıyla da e-postasıyla da aranınca çıkmaz (FR-61)")
	void hidesAdmin() throws Exception {
		list("").andExpect(jsonPath("$.items", hasSize(0)));
		list(admin.getFullName()).andExpect(jsonPath("$.items", hasSize(0)));
		list(admin.getEmail()).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	@DisplayName("Yönetici ve olmayan kullanıcı askıya alınamaz, yeniden açılamaz; 404 döner (FR-61)")
	void protectsAdmin() throws Exception {
		for (Long id : new Long[] {admin.getId(), 0L}) {
			for (String action : new String[] {"suspend", "reactivate"}) {
				mvc.perform(post("/api/admin/users/" + id + "/" + action).header("Authorization", adminLogin))
						.andExpect(status().isNotFound())
						.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			}
		}

		assertThat(userRepository.findById(admin.getId()).orElseThrow().getSuspendedAt()).isNull();
		list("").andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kullanıcı sayısı artınca sorgu sayısı artmaz")
	void usesSameQueryCount() throws Exception {
		addUsers("Cem", "Su", "Şule");
		// İlk istek oturumun son kullanım zamanını da yazabilir; sayıma girmez
		countQueries();

		long queriesForThree = countQueries();
		for (int i = 0; i < 6; i++) {
			testBusinesses.create();
		}

		assertThat(countQueries()).isEqualTo(queriesForThree);
	}

	// Yardımcılar

	private void addUsers(String... fullNames) {
		for (int i = 0; i < fullNames.length; i++) {
			addUser(fullNames[i], "uye" + i + "@example.com");
		}
	}

	private User addUser(String fullName, String email) {
		User user = testUsers.create(UserRole.PLAYER);
		user.setFullName(fullName);
		user.setEmail(email);
		return userRepository.save(user);
	}

	private ResultActions list(String search) throws Exception {
		return mvc.perform(get("/api/admin/users").param("search", search).header("Authorization", adminLogin));
	}

	/** İkişer kişilik sayfalardan biri. */
	private ResultActions page(int page) throws Exception {
		return mvc.perform(get("/api/admin/users?size=2&page=" + page).header("Authorization", adminLogin));
	}

	private long countQueries() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		list("").andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

}
