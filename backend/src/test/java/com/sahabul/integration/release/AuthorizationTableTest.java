package com.sahabul.integration.release;

import static com.sahabul.enums.UserRole.ADMIN;
import static com.sahabul.enums.UserRole.EMPLOYEE;
import static com.sahabul.enums.UserRole.OWNER;
import static com.sahabul.enums.UserRole.PLAYER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.auth.AccessRule;
import com.sahabul.auth.AccessRules;
import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Yetki tablosunun bütün hücreleri. Tablo elle yazılır; AccessRules'taki yanlış izin ancak böyle görünür. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, FakeMailService.class})
@SpringBootTest
@AutoConfigureMockMvc
class AuthorizationTableTest {

	/** Tablonun bir satırı: işlem, girişsiz açık olup olmadığı, izinli roller ve işlemin adresleri. */
	private record Row(String action, boolean open, Set<UserRole> roles, List<String> addresses) {
	}

	private static final List<Row> TABLE = List.of(
			// Hesap
			signedOut("Kaydolma, e-posta doğrulama", "POST /api/auth/register", "POST /api/auth/register/verify"),
			signedOut("Giriş, parola sıfırlama", "POST /api/auth/login", "POST /api/auth/password-reset",
					"POST /api/auth/password-reset/verify", "POST /api/auth/password-reset/confirm"),
			only("Çıkış", Set.of(PLAYER, OWNER, EMPLOYEE, ADMIN), "POST /api/auth/logout"),
			only("Ad ve telefon değiştirme", Set.of(PLAYER, OWNER, EMPLOYEE), "PUT /api/account/name",
					"PUT /api/account/phone"),
			only("Parola değiştirme", Set.of(PLAYER, OWNER, EMPLOYEE, ADMIN), "PUT /api/account/password"),
			signedOut("Çalışan davetini girişsiz kabul etme", "POST /api/invitations/verify",
					"POST /api/invitations/accept"),
			only("Çalışan davetini oyuncu olarak kabul etme", Set.of(PLAYER), "POST /api/invitations/accept-as-player"),
			only("Bildirimleri görme", Set.of(PLAYER, OWNER, EMPLOYEE), "GET /api/notifications",
					"GET /api/notifications/unread-count", "POST /api/notifications/{id}/read",
					"POST /api/notifications/read-all", "PUT /api/notifications/device-token"),

			// İşletme ve saha
			everyone("Saha arama; ayrıntı, fiyat, yorum ve saatleri görme", "GET /api/pitches", "GET /api/pitches/{id}",
					"GET /api/pitches/{id}/slots", "GET /api/pitches/{id}/reviews"),
			only("Favoriler", Set.of(PLAYER), "GET /api/favorites", "PUT /api/favorites/{pitchId}",
					"DELETE /api/favorites/{pitchId}"),
			only("İşletme başvurusu yapma ve düzeltme", Set.of(OWNER), "GET /api/business",
					"PUT /api/business/application"),
			only("Başvuruyu onaylama veya reddetme", Set.of(ADMIN), "POST /api/admin/businesses/{id}/approve",
					"POST /api/admin/businesses/{id}/reject"),
			only("İşletmeleri ve başvuruları listeleme, işletme arama", Set.of(ADMIN), "GET /api/admin/businesses",
					"GET /api/admin/businesses/pending-count", "GET /api/admin/businesses/{id}"),
			only("İşletme bilgilerini değiştirme", Set.of(OWNER), "PUT /api/business"),
			only("Çalışan davet etme, daveti iptal etme, çalışan çıkarma", Set.of(OWNER), "GET /api/business/staff",
					"POST /api/business/invitations", "POST /api/business/invitation-recipients/{id}/resend",
					"POST /api/business/invitation-recipients/{id}/cancel", "POST /api/business/employees/{id}/remove"),
			only("Saha ekleme, yayına alma, yayından kaldırma", Set.of(OWNER), "POST /api/business/pitches",
					"POST /api/business/pitches/{id}/publish", "POST /api/business/pitches/{id}/unpublish"),
			only("Saha bilgisi ve fotoğraf düzenleme", Set.of(OWNER, EMPLOYEE), "GET /api/business/pitches",
					"GET /api/business/pitches/{id}", "PUT /api/business/pitches/{id}",
					"POST /api/business/pitches/{id}/photos", "DELETE /api/business/pitches/{id}/photos/{photoId}",
					"POST /api/business/pitches/{id}/photos/{photoId}/cover"),
			only("Çalışma saatlerini değiştirme", Set.of(OWNER, EMPLOYEE),
					"GET /api/business/pitches/{id}/working-hours", "PUT /api/business/pitches/{id}/working-hours"),
			only("Fiyat girme ve değiştirme", Set.of(OWNER), "PUT /api/business/pitches/{id}/prices"),
			only("Raporlar", Set.of(OWNER), "GET /api/business/report"),

			// Rezervasyon ve ödeme
			only("Saat ayırma ve bırakma, ödeme, ödeme sonucunu sorma", Set.of(PLAYER), "POST /api/bookings",
					"DELETE /api/bookings/{id}/hold", "POST /api/bookings/{id}/payments",
					"GET /api/bookings/{id}/payments/{requestId}"),
			only("Kendi rezervasyonlarını listeleme", Set.of(PLAYER), "GET /api/bookings"),
			only("Rezervasyonun ayrıntısını, iadesini ve müşterisini görme", Set.of(PLAYER, OWNER, EMPLOYEE, ADMIN),
					"GET /api/bookings/{id}"),
			only("Oyuncu olarak iptal", Set.of(PLAYER), "POST /api/bookings/{id}/cancel"),
			only("Kendi işletmesinin takvimini açma", Set.of(OWNER, EMPLOYEE), "GET /api/business/calendar"),
			only("Seçtiği işletmenin takvimini açma", Set.of(ADMIN), "GET /api/admin/businesses/{id}/calendar"),
			only("Takvimin gününü görme", Set.of(OWNER, EMPLOYEE, ADMIN), "GET /api/pitches/{id}/calendar"),
			only("Telefon rezervasyonu girme", Set.of(OWNER, EMPLOYEE),
					"POST /api/business/pitches/{id}/phone-bookings"),
			only("Saat kapatma ve açma", Set.of(OWNER, EMPLOYEE), "POST /api/business/pitches/{id}/closures",
					"DELETE /api/business/pitches/{id}/closures/{closureId}"),
			only("Gerekçeyle iptal", Set.of(OWNER, EMPLOYEE, ADMIN), "POST /api/bookings/{id}/staff-cancel"),

			// Yorum, ilan ve yönetim
			only("Puan ve yorum yazma", Set.of(PLAYER), "POST /api/bookings/{id}/review"),
			only("Yoruma cevap yazma", Set.of(PLAYER, OWNER), "POST /api/reviews/{id}/replies"),
			only("İlanları arama ve görme", Set.of(PLAYER), "GET /api/ads", "GET /api/ads/{id}"),
			only("Kendi ilanlarını ve isteklerini görme", Set.of(PLAYER), "GET /api/ads/mine",
					"GET /api/join-requests"),
			only("İlan açma ve kapatma, isteği cevaplama, oyuncuyu çıkarma", Set.of(PLAYER), "POST /api/ads",
					"POST /api/ads/{id}/close", "POST /api/join-requests/{id}/accept",
					"POST /api/join-requests/{id}/reject", "POST /api/join-requests/{id}/remove"),
			only("Katılma isteği gönderme", Set.of(PLAYER), "POST /api/ads/{id}/requests"),
			only("İsteği geri çekme, katılımdan vazgeçme", Set.of(PLAYER), "POST /api/join-requests/{id}/withdraw",
					"POST /api/join-requests/{id}/leave"),
			only("Yorum ve cevap şikâyet etme", Set.of(PLAYER, OWNER, EMPLOYEE), "POST /api/reviews/{id}/complaints",
					"POST /api/replies/{id}/complaints"),
			only("İlan şikâyet etme", Set.of(PLAYER), "POST /api/ads/{id}/complaints"),
			only("Şikâyetleri görme ve sonuçlandırma", Set.of(ADMIN), "GET /api/admin/complaints",
					"GET /api/admin/complaints/pending-count", "GET /api/admin/complaints/{id}",
					"POST /api/admin/complaints/{id}/reject", "POST /api/admin/complaints/{id}/remove-content"),
			only("Kullanıcıları listeleme, askıya alma ve yeniden açma", Set.of(ADMIN), "GET /api/admin/users",
					"POST /api/admin/users/{id}/suspend", "POST /api/admin/users/{id}/reactivate"),

			// Tabloda satırı olmayanlar
			everyone("Sağlık kontrolü, iller ve fotoğraflar", "GET /api/health", "GET /api/provinces",
					"GET /api/photos/{id}", "GET /api/photos/{id}/thumbnail"),
			only("Kendi hesabını görme", Set.of(PLAYER, OWNER, EMPLOYEE, ADMIN), "GET /api/account"));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private JdbcTemplate jdbc;

	@BeforeEach
	void clear() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
	}

	@Test
	@DisplayName("Koddaki izin listesi, yetki tablosuyla aynıdır (FR-10)")
	void rulesMatchTable() {
		List<String> expected = new ArrayList<>();
		for (Row row : TABLE) {
			for (String address : row.addresses()) {
				expected.add(address + " " + permission(row.open(), row.roles()));
			}
		}

		List<String> actual = new ArrayList<>();
		for (AccessRule rule : new AccessRules().all()) {
			actual.add(rule.method() + " " + rule.pattern() + " " + permission(rule.open(), rule.roles()));
		}

		assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
	}

	@Test
	@DisplayName("Girişsiz istek yalnız herkese açık işlemlerde kabul edilir, diğerlerinde 401 alır (FR-10)")
	void checksSignedOutColumn() throws Exception {
		for (Row row : TABLE) {
			for (String address : row.addresses()) {
				int status = send(address, null).getStatus();

				if (row.open()) {
					assertThat(status).as(row.action() + ": " + address).isNotEqualTo(401).isLessThan(500);
				} else {
					assertThat(status).as(row.action() + ": " + address).isEqualTo(401);
				}
			}
		}
	}

	@ParameterizedTest
	@EnumSource(UserRole.class)
	@DisplayName("Her rol yalnız tabloda izinli olduğu işlemleri yapar, diğerlerinde 403 alır (FR-10)")
	void checksRoleColumn(UserRole role) throws Exception {
		User user = createWorkingUser(role);

		for (Row row : TABLE) {
			// "Oturum kapalıyken" yazan hücreler denenmez
			if (row.open() && row.roles().isEmpty()) {
				continue;
			}
			for (String address : row.addresses()) {
				// Çıkış ve parola değiştirme oturumu kapatabilir; her hücre yeni oturumla denenir
				MockHttpServletResponse response = send(address, testUsers.login(user));

				if (row.roles().contains(role)) {
					assertThat(response.getStatus()).as(row.action() + ": " + address).isNotEqualTo(401)
							.isLessThan(500);
					assertThat(response.getContentAsString()).as(row.action() + ": " + address)
							.doesNotContain("ACCESS_DENIED");
				} else {
					assertThat(response.getStatus()).as(row.action() + ": " + address).isEqualTo(403);
					assertThat(response.getContentAsString()).as(row.action() + ": " + address)
							.contains("ACCESS_DENIED");
				}
			}
		}
	}

	@ParameterizedTest
	@EnumSource(UserRole.class)
	@DisplayName("Her rol, oturumu kapalıyken parolasını sıfırlayıp girer; eski oturumu geçmez (FR-05, FR-10)")
	void resetsPasswordSignedOut(UserRole role) throws Exception {
		User user = createWorkingUser(role);
		String oldLogin = testUsers.login(user);
		mvc.perform(get("/api/account").header("Authorization", oldLogin)).andExpect(status().isOk());

		postJson("/api/auth/password-reset", """
				{"email": "%s"}""".formatted(user.getEmail())).andExpect(status().isNoContent());
		// Kod arka planda gönderilir
		await().until(() -> mail.countFor(user.getEmail()) == 1);
		String code = mail.lastCodeFor(user.getEmail());
		postJson("/api/auth/password-reset/verify", """
				{"email": "%s", "code": "%s"}""".formatted(user.getEmail(), code)).andExpect(status().isNoContent());
		postJson("/api/auth/password-reset/confirm", """
				{"email": "%s", "code": "%s", "password": "yeniparola1"}""".formatted(user.getEmail(), code))
				.andExpect(status().isNoContent());

		postJson("/api/auth/login", """
				{"email": "%s", "password": "yeniparola1"}""".formatted(user.getEmail())).andExpect(status().isOk())
				.andExpect(jsonPath("$.account.role").value(role.name()));
		mvc.perform(get("/api/account").header("Authorization", oldLogin)).andExpect(status().isUnauthorized());
	}

	// Yardımcılar

	/** Girişsiz de her rolle de yapılan işlem. */
	private static Row everyone(String action, String... addresses) {
		return new Row(action, true, Set.of(UserRole.values()), List.of(addresses));
	}

	/** Girişsiz yapılan, rol sütunlarında "Oturum kapalıyken" yazan işlem. */
	private static Row signedOut(String action, String... addresses) {
		return new Row(action, true, Set.of(), List.of(addresses));
	}

	/** Yalnız verilen rollerin yaptığı işlem. */
	private static Row only(String action, Set<UserRole> roles, String... addresses) {
		return new Row(action, false, roles, List.of(addresses));
	}

	private String permission(boolean open, Set<UserRole> roles) {
		return open ? "herkes" : new TreeSet<>(roles).toString();
	}

	/** Sahibin işletmesi onaylıdır, çalışan bir işletmeye bağlıdır; ikisi de işini yapabilir. */
	private User createWorkingUser(UserRole role) {
		if (role == PLAYER || role == ADMIN) {
			return testUsers.create(role);
		}
		Business business = testBusinesses.create();
		return role == OWNER ? business.getOwner() : testBusinesses.hire(business);
	}

	/** "POST /api/ads/{id}/close" adresine, olmayan bir kimlikle ve gövdesiz istek gönderir. */
	private MockHttpServletResponse send(String address, String login) throws Exception {
		String[] parts = address.split(" ");
		String url = parts[1].replaceAll("\\{[^}]+}", "999999999");
		MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(parts[0]), url);
		if (login != null) {
			request.header("Authorization", login);
		}
		return mvc.perform(request).andReturn().getResponse();
	}

	private ResultActions postJson(String url, String body) throws Exception {
		return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
	}

}
