package com.sahabul.integration.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class,
		FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class SuspensionTest {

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
	private TestBusinesses testBusinesses;

	@Autowired
	private TestAds testAds;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	private User admin;

	private Business business;

	private Pitch pitch;

	private User player;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveUsers() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		admin = testUsers.create(UserRole.ADMIN);
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
	}

	// Oturum

	@Test
	@DisplayName("Askıya alınan kişinin bütün oturumları hemen kapanır, girişi reddedilir (FR-61)")
	void closesSessions() throws Exception {
		setPassword(player);
		String phoneLogin = testUsers.login(player);
		String tabletLogin = testUsers.login(player);

		suspend(player).andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(player.getId()))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.suspendedAt").isNotEmpty());

		account(phoneLogin).andExpect(status().isUnauthorized());
		account(tabletLogin).andExpect(status().isUnauthorized());
		login(player).andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
	}

	@Test
	@DisplayName("İkinci askıya alma 200 alır, ilk askı zamanını değiştirmez (FR-61)")
	void repeatsSuspensionSafely() throws Exception {
		String firstTime = suspendedAt(suspend(player));
		clock.advance(Duration.ofMinutes(5));

		String secondTime = suspendedAt(suspend(player).andExpect(status().isOk()));

		assertThat(secondTime).isEqualTo(firstTime);
	}

	@Test
	@DisplayName("Yeniden açılan kişi giriş yapabilir ama eski oturumu geri gelmez (FR-61)")
	void reactivates() throws Exception {
		setPassword(player);
		String oldLogin = testUsers.login(player);
		suspend(player);

		reactivate(player).andExpect(status().isOk()).andExpect(jsonPath("$.suspendedAt").isEmpty());

		account(oldLogin).andExpect(status().isUnauthorized());
		login(player).andExpect(status().isOk());
		reactivate(player).andExpect(status().isOk()).andExpect(jsonPath("$.suspendedAt").isEmpty());
	}

	// Diğer hesap durumları

	@ParameterizedTest
	@CsvSource({"PLAYER, UNVERIFIED", "EMPLOYEE, PASSIVE"})
	@DisplayName("Doğrulanmamış ve pasif hesap askıdayken yeniden kaydolamaz, açılınca eski durumuna döner (FR-61)")
	void suspendsInactiveAccount(UserRole role, UserStatus status) throws Exception {
		User user = testUsers.create(role);
		jdbc.update("UPDATE users SET status = ? WHERE id = ?", status.name(), user.getId());

		suspend(user).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(status.name()))
				.andExpect(jsonPath("$.suspendedAt").isNotEmpty());
		register(user.getEmail()).andExpect(status().isConflict());

		reactivate(user).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(status.name()))
				.andExpect(jsonPath("$.suspendedAt").isEmpty());
		register(user.getEmail()).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Askıya alınan çalışanın sahibi etkilenmez; sahip onu çıkarınca hesap pasif olur, askı sürer (FR-14, FR-61)")
	void suspendsEmployee() throws Exception {
		User employeeUser = testUsers.create(UserRole.EMPLOYEE);
		Employee employee = testBusinesses.hire(business, employeeUser);
		String employeeLogin = testUsers.login(employeeUser);
		String ownerLogin = testUsers.login(business.getOwner());

		suspend(employeeUser).andExpect(status().isOk());

		account(employeeLogin).andExpect(status().isUnauthorized());
		account(ownerLogin).andExpect(status().isOk());
		send(business.getOwner(), "/api/business/employees/" + employee.getId() + "/remove", "")
				.andExpect(status().isOk());
		assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ? AND suspended_at IS NOT NULL",
				String.class, employeeUser.getId())).isEqualTo("PASSIVE");
	}

	// Oyuncunun ilanları ve istekleri

	@Test
	@DisplayName("Askıya alınan oyuncunun açık ve dolmuş ilanları kapanır, bekleyenler düşer ve bir kez bildirim alır (FR-71)")
	void closesAds() throws Exception {
		AdPosition openRow = addAd(player, slot(18));
		AdPosition fullRow = addAd(player, slot(20));
		jdbc.update("UPDATE player_ads SET status = 'FULL' WHERE id = ?", fullRow.getAd().getId());
		JoinRequest first = testAds.addRequest(openRow, JoinRequestStatus.PENDING);
		JoinRequest second = testAds.addRequest(fullRow, JoinRequestStatus.PENDING);

		suspend(player).andExpect(status().isOk());

		assertThat(adOf(openRow)).isEqualTo("CLOSED SUSPENDED");
		assertThat(adOf(fullRow)).isEqualTo("CLOSED SUSPENDED");
		assertThat(statusOf(first)).isEqualTo("DROPPED");
		assertThat(statusOf(second)).isEqualTo("DROPPED");
		assertThat(titlesOf(first.getPlayer())).containsExactly("İlan kapandı");
		assertThat(titlesOf(second.getPlayer())).containsExactly("İlan kapandı");
	}

	@Test
	@DisplayName("Kabul edilmiş oyuncu, ilan sahibi askıya alınsa da katılımını ve telefonu görür (FR-53, FR-71)")
	void keepsParticipant() throws Exception {
		AdPosition row = addAd(player, slot(20));
		JoinRequest accepted = testAds.addRequest(row, JoinRequestStatus.ACCEPTED);

		suspend(player);

		mvc.perform(get("/api/ads/" + row.getAd().getId())
				.header("Authorization", testUsers.login(accepted.getPlayer())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.myRequest.status").value("ACCEPTED"))
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(player.getPhone()));
		assertThat(titlesOf(accepted.getPlayer())).isEmpty();
	}

	@Test
	@DisplayName("Sahibinin önceden kapattığı ilanın kapanma nedeni değişmez (FR-71)")
	void keepsReasonOfClosedAd() throws Exception {
		AdPosition row = addAd(player, slot(20));
		send(player, "/api/ads/" + row.getAd().getId() + "/close", "").andExpect(status().isOk());

		suspend(player);

		assertThat(adOf(row)).isEqualTo("CLOSED OWNER");
	}

	@Test
	@DisplayName("Askıya alınan oyuncunun bekleyen isteği düşer; ilan açık kalır, sahibine bildirim gitmez (FR-71)")
	void dropsSentRequest() throws Exception {
		AdPosition row = addAd(testUsers.create(UserRole.PLAYER), slot(20));
		JoinRequest own = testAds.addRequest(row, player, JoinRequestStatus.PENDING);
		JoinRequest other = testAds.addRequest(row, JoinRequestStatus.PENDING);
		jdbc.update("UPDATE join_requests SET status_changed_at = '2026-01-01T00:00:00Z'");

		suspend(player);

		assertThat(statusOf(own)).isEqualTo("DROPPED");
		assertThat(jdbc.queryForObject("SELECT status_changed_at > '2026-01-01T00:00:00Z' FROM join_requests WHERE id = ?",
				Boolean.class, own.getId())).isTrue();
		assertThat(statusOf(other)).isEqualTo("PENDING");
		assertThat(adOf(row)).isEqualTo("OPEN null");
		assertThat(countNotifications()).isZero();
	}

	@Test
	@DisplayName("Askıya alınan oyuncunun kabul ve ret edilmiş istekleri değişmez (FR-71)")
	void keepsAnsweredRequests() throws Exception {
		User adOwner = testUsers.create(UserRole.PLAYER);
		JoinRequest accepted = testAds.addRequest(addAd(adOwner, slot(18)), player, JoinRequestStatus.ACCEPTED);
		JoinRequest rejected = testAds.addRequest(addAd(adOwner, slot(20)), player, JoinRequestStatus.REJECTED);

		suspend(player);

		assertThat(statusOf(accepted)).isEqualTo("ACCEPTED");
		assertThat(statusOf(rejected)).isEqualTo("REJECTED");
	}

	@Test
	@DisplayName("Maça 31 dakika kala ilan kapanır ve bekleyen oyuncuya bildirim gider (FR-55, FR-71)")
	void closesAdBeforeLimit() throws Exception {
		AdPosition row = addAd(player, slot(20));
		JoinRequest pending = testAds.addRequest(row, JoinRequestStatus.PENDING);
		clock.set(slot(20).minus(Duration.ofMinutes(31)));

		suspend(player);

		assertThat(adOf(row)).isEqualTo("CLOSED SUSPENDED");
		assertThat(titlesOf(pending.getPlayer())).containsExactly("İlan kapandı");
	}

	@Test
	@DisplayName("Maça 20 dakika kala ilanın ve isteklerin kaydı değişmez (FR-55, FR-71)")
	void ignoresAdAfterLimit() throws Exception {
		AdPosition ownRow = addAd(player, slot(20));
		JoinRequest received = testAds.addRequest(ownRow, JoinRequestStatus.PENDING);
		Pitch otherPitch = testBusinesses.addPublishedPitch(business, "B Sahası");
		AdPosition otherRow = testAds.addPosition(testAds.add(testBusinesses.addBooking(otherPitch, slot(20))),
				PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		JoinRequest sent = testAds.addRequest(otherRow, player, JoinRequestStatus.PENDING);
		clock.set(slot(20).minus(Duration.ofMinutes(20)));

		suspend(player);

		assertThat(adOf(ownRow)).isEqualTo("OPEN null");
		assertThat(statusOf(received)).isEqualTo("PENDING");
		assertThat(statusOf(sent)).isEqualTo("PENDING");
		assertThat(countNotifications()).isZero();
	}

	// Sahip

	@Test
	@DisplayName("Sahibi askıdaki işletmenin sahası görünmez, yeni rezervasyon ve davet kabulü alınmaz; askı kalkınca açılır (FR-70)")
	void restrictsBusinessOfSuspendedOwner() throws Exception {
		User employee = testBusinesses.hire(business);
		send(business.getOwner(), "/api/business/invitations", """
				{"wantedCount": 1, "people": [{"fullName": "Davetli Kişi", "email": "davetli@example.com"}]}""")
				.andExpect(status().isCreated());

		suspend(business.getOwner());

		mvc.perform(get("/api/pitches/" + pitch.getId())).andExpect(status().isNotFound());
		hold(slot(18)).andExpect(status().isNotFound());
		bookByPhone(employee, slot(19)).andExpect(jsonPath("$.code").value("OWNER_SUSPENDED"));
		verifyInvitation().andExpect(jsonPath("$.code").value("INVITATION_UNAVAILABLE"));

		reactivate(business.getOwner());

		mvc.perform(get("/api/pitches/" + pitch.getId())).andExpect(status().isOk());
		hold(slot(18)).andExpect(status().isCreated());
		bookByPhone(employee, slot(19)).andExpect(status().isCreated());
		verifyInvitation().andExpect(status().isOk());
	}

	@Test
	@DisplayName("Sahibi askıdayken çalışan takvimi görür ve rezervasyon iptal eder (FR-70)")
	void letsEmployeeCancel() throws Exception {
		User employee = testBusinesses.hire(business);
		String employeeLogin = testUsers.login(employee);
		Booking booking = testBusinesses.addPhoneBooking(pitch, slot(20));

		suspend(business.getOwner());

		// Çalışanın açık oturumu da sürer
		mvc.perform(get("/api/business/calendar").header("Authorization", employeeLogin)).andExpect(status().isOk());
		send(employee, "/api/bookings/" + booking.getId() + "/staff-cancel", "{\"reason\": \"Zemin bakımı\"}")
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Sahip askıya alınmadan ayrılmış saat ödenir, sahadaki oyuncu ilanı açık kalır (FR-70)")
	void keepsHoldAndAd() throws Exception {
		AdPosition row = addAd(testUsers.create(UserRole.PLAYER), slot(20));
		String response = hold(slot(18)).andExpect(status().isCreated()).andReturn().getResponse()
				.getContentAsString();
		Integer bookingId = JsonPath.read(response, "$.id");

		suspend(business.getOwner());

		send(player, "/api/bookings/" + bookingId + "/payments", """
				{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "4111111111111111",
				 "expiry": "12/40", "cvv": "123"}""".formatted(UUID.randomUUID()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCEEDED"));
		assertThat(adOf(row)).isEqualTo("OPEN null");
	}

	// Yardımcılar

	private Instant slot(int hour) {
		return TurkeyTime.at(tuesday, hour);
	}

	/** Oyuncunun yeni rezervasyonuna, üç forvet arayan açık ilan kaydeder; ilanın satırını döndürür. */
	private AdPosition addAd(User owner, Instant startsAt) {
		Booking booking = testBusinesses.addBooking(pitch, startsAt);
		jdbc.update("UPDATE bookings SET player_id = ? WHERE id = ?", owner.getId(), booking.getId());
		PlayerAd ad = testAds.add(booking);
		return testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 3);
	}

	private ResultActions suspend(User user) throws Exception {
		return send(admin, "/api/admin/users/" + user.getId() + "/suspend", "");
	}

	private ResultActions reactivate(User user) throws Exception {
		return send(admin, "/api/admin/users/" + user.getId() + "/reactivate", "");
	}

	private String suspendedAt(ResultActions response) throws Exception {
		return JsonPath.read(response.andReturn().getResponse().getContentAsString(), "$.suspendedAt");
	}

	private ResultActions send(User user, String address, String body) throws Exception {
		return mvc.perform(post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions login(User user) throws Exception {
		return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(user.getEmail(), PASSWORD)));
	}

	/** Kullanıcının API'den giriş yapabileceği parolayı kaydeder. */
	private void setPassword(User user) {
		jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", passwordEncoder.encode(PASSWORD), user.getId());
	}

	private ResultActions account(String login) throws Exception {
		return mvc.perform(get("/api/account").header("Authorization", login));
	}

	private ResultActions register(String email) throws Exception {
		return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
				{"role": "PLAYER", "fullName": "Yeni Oyuncu", "email": "%s", "phone": "+905550000001",
				 "password": "%s"}""".formatted(email, PASSWORD)));
	}

	private ResultActions hold(Instant startsAt) throws Exception {
		return send(player, "/api/bookings",
				"{\"pitchId\": %d, \"startsAt\": \"%s\"}".formatted(pitch.getId(), startsAt));
	}

	private ResultActions bookByPhone(User employee, Instant startsAt) throws Exception {
		return send(employee, "/api/business/pitches/" + pitch.getId() + "/phone-bookings", """
				{"startsAt": "%s", "customerName": "Örnek Müşteri", "customerPhone": "+905550000002"}"""
				.formatted(startsAt));
	}

	private ResultActions verifyInvitation() throws Exception {
		return mvc.perform(post("/api/invitations/verify").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"davetli@example.com\", \"code\": \"%s\"}"
						.formatted(mail.lastCodeFor("davetli@example.com"))));
	}

	/** İlanın durumu ve kapanma nedeni, "CLOSED OWNER" gibi. */
	private String adOf(AdPosition row) {
		return jdbc.queryForObject("SELECT status || ' ' || coalesce(close_reason, 'null') FROM player_ads WHERE id = ?",
				String.class, row.getAd().getId());
	}

	private String statusOf(JoinRequest request) {
		return jdbc.queryForObject("SELECT status FROM join_requests WHERE id = ?", String.class, request.getId());
	}

	/** Kişiye giden bildirimlerin başlıkları. */
	private List<String> titlesOf(User user) {
		return jdbc.queryForList("SELECT title FROM notifications WHERE user_id = ? ORDER BY id", String.class,
				user.getId());
	}

	private int countNotifications() {
		return jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
	}

}
