package com.sahabul.integration.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.auth.SessionTokens;
import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.TestAccessRules;
import com.sahabul.support.TestControllerImpl;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * /api/test/open herkese, /api/test/player yalnız oyuncuya açık test adresleridir.
 * Geçersiz anahtar, herkese açık /api/health adresinde sınanır; orada bile 401 almalıdır.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestControllerImpl.class, TestAccessRules.class})
@SpringBootTest
@AutoConfigureMockMvc
class SessionAuthenticationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private SessionRepository sessionRepository;

	private User player;

	@BeforeEach
	void savePlayer() {
		player = testUsers.create(UserRole.PLAYER);
	}

	// Anahtarsız istek

	@Test
	@DisplayName("Oturum açmadan kapalı adrese girilemez (FR-10)")
	void closedAddressNeedsSession() throws Exception {
		ResultActions response = mvc.perform(post("/api/test/player"));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Açık adrese oturum açmadan girilir, kullanıcı bilgisi boştur (FR-10)")
	void openAddressWorksWithoutSession() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/open"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.signedIn").value(false));
	}

	@Test
	@DisplayName("Bearer ile başlamayan başlık, oturum açılmamış sayılır (FR-10)")
	void otherHeaderCountsAsSignedOut() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/open").header("Authorization", "Basic abc"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.signedIn").value(false));
	}

	// Geçerli anahtar

	@Test
	@DisplayName("Geçerli anahtarla kullanıcının kimliği ve rolü bulunur (FR-10)")
	void findsUserOfValidToken() throws Exception {
		String authorization = testUsers.login(player);

		ResultActions response = mvc.perform(get("/api/test/open").header("Authorization", authorization));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.userId").value(player.getId()));
		response.andExpect(jsonPath("$.role").value("PLAYER"));
	}

	@Test
	@DisplayName("30 güne 5 dakika kalan oturum hâlâ geçerlidir (FR-10)")
	void acceptsSessionBeforeIdleLimit() throws Exception {
		Instant lastUsedAt = Instant.now().minus(Duration.ofDays(30)).plus(Duration.ofMinutes(5));
		String authorization = testUsers.login(player, lastUsedAt);

		ResultActions response = mvc.perform(get("/api/health").header("Authorization", authorization));

		response.andExpect(status().isOk());
	}

	// Geçersiz anahtar

	@Test
	@DisplayName("Tanınmayan anahtar açık adreste bile reddedilir (FR-10)")
	void rejectsUnknownToken() throws Exception {
		ResultActions response = mvc.perform(get("/api/health").header("Authorization", "Bearer yanlis-anahtar"));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Anahtarı yazılmamış Bearer başlığı reddedilir (FR-10)")
	void rejectsEmptyToken() throws Exception {
		ResultActions response = mvc.perform(get("/api/health").header("Authorization", "Bearer"));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Silinmiş oturumun anahtarı reddedilir (FR-10)")
	void rejectsDeletedSession() throws Exception {
		String authorization = testUsers.login(player);
		Session session = findSession(authorization);
		sessionRepository.delete(session);

		ResultActions response = mvc.perform(get("/api/health").header("Authorization", authorization));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("30 gün 1 dakikadır kullanılmayan oturum reddedilir (FR-10)")
	void rejectsIdleSession() throws Exception {
		Instant lastUsedAt = Instant.now().minus(Duration.ofDays(30)).minus(Duration.ofMinutes(1));
		String authorization = testUsers.login(player, lastUsedAt);

		ResultActions response = mvc.perform(get("/api/health").header("Authorization", authorization));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Askıya alınan hesabın açık oturumu reddedilir (FR-10)")
	void rejectsSuspendedAccount() throws Exception {
		String authorization = testUsers.login(player);
		player.setSuspendedAt(Instant.now());
		userRepository.save(player);

		ResultActions response = mvc.perform(get("/api/health").header("Authorization", authorization));

		response.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Pasif hesabın açık oturumu reddedilir (FR-10)")
	void rejectsPassiveAccount() throws Exception {
		String authorization = testUsers.login(player);
		player.setStatus(UserStatus.PASSIVE);
		userRepository.save(player);

		ResultActions response = mvc.perform(get("/api/health").header("Authorization", authorization));

		response.andExpect(status().isUnauthorized());
	}

	// Son kullanım zamanı: veritabanına en çok saatte bir yazılır

	@Test
	@DisplayName("61 dakika önce kullanılan oturumun son kullanım zamanı yenilenir (FR-10)")
	void refreshesOldLastUsedTime() throws Exception {
		Instant beforeRequest = Instant.now();
		String authorization = testUsers.login(player, beforeRequest.minus(Duration.ofMinutes(61)));

		mvc.perform(get("/api/health").header("Authorization", authorization));

		// 1 saniye pay: veritabanı zamanı yuvarlayarak saklar
		Session session = findSession(authorization);
		assertThat(session.getLastUsedAt()).isAfter(beforeRequest.minusSeconds(1));
	}

	@Test
	@DisplayName("30 dakika önce kullanılan oturumun son kullanım zamanı değişmez (FR-10)")
	void keepsRecentLastUsedTime() throws Exception {
		// Veritabanı saniyenin milyarda birini saklamaz; karşılaştırma için zaman tam saniyeye indirilir
		Instant lastUsedAt = Instant.now().minus(Duration.ofMinutes(30)).truncatedTo(ChronoUnit.SECONDS);
		String authorization = testUsers.login(player, lastUsedAt);

		mvc.perform(get("/api/health").header("Authorization", authorization));

		Session session = findSession(authorization);
		assertThat(session.getLastUsedAt()).isEqualTo(lastUsedAt);
	}

	// Rol

	@Test
	@DisplayName("Doğru roldeki kullanıcı kapalı adresi kullanır (FR-10)")
	void acceptsRightRole() throws Exception {
		String authorization = testUsers.login(player);

		ResultActions response = mvc.perform(post("/api/test/player")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Örnek", "count": 1}
						"""));

		response.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Yanlış roldeki kullanıcı, isteği eksik olsa da yetkisiz cevabı alır (FR-10)")
	void rejectsWrongRoleBeforeReadingBody() throws Exception {
		User owner = testUsers.create(UserRole.OWNER);
		String authorization = testUsers.login(owner);

		// İstek gövdesi yok; rol önce kontrol edildiği için cevap 400 değil 403'tür
		ResultActions response = mvc.perform(post("/api/test/player").header("Authorization", authorization));

		response.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("Rolü değişen kullanıcı, açık oturumunda yeni rolüyle işlem görür (FR-10)")
	void readsRoleOnEveryRequest() throws Exception {
		String authorization = testUsers.login(player);
		player.setRole(UserRole.EMPLOYEE);
		userRepository.save(player);

		ResultActions response = mvc.perform(get("/api/test/open").header("Authorization", authorization));

		response.andExpect(jsonPath("$.role").value("EMPLOYEE"));
	}

	// Yardımcılar

	/** Oturumu veritabanından okur; veritabanında anahtarın kendisi değil özeti durur. */
	private Session findSession(String authorization) {
		String token = authorization.replace("Bearer ", "");
		return sessionRepository.findWithUserByTokenHash(SessionTokens.hash(token)).orElseThrow();
	}

}
