package com.sahabul.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.support.FakePushSender;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestNotificationEvent;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		FakePushSender.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class RoleNotificationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakePushSender pushSender;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private ApplicationEventPublisher eventPublisher;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private User player;

	@BeforeEach
	void savePlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		pushSender.reset();
		clock.reset();
		business = testBusinesses.create();
		player = testUsers.create(UserRole.PLAYER);
	}

	@Test
	@DisplayName("Oyuncu çalışan olunca yalnız işletme bildirimlerini görür (FR-57)")
	void hidesPlayerNotifications() throws Exception {
		notify(NotificationType.REFUND_ISSUED, player);
		becomeEmployee(business);
		notify(NotificationType.BOOKING_CONFIRMED, player);
		notify(NotificationType.NEW_BOOKING, player);

		list().andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].type", contains("NEW_BOOKING")))
				.andExpect(jsonPath("$.totalItems").value(1));
		assertUnreadCount(1);
	}

	@Test
	@DisplayName("Oyuncuya dönünce eski ve çalışırken gelen oyuncu bildirimleri okunmamış olarak görünür (FR-57)")
	void showsPlayerNotificationsAgain() throws Exception {
		notify(NotificationType.REFUND_ISSUED, player);
		becomeEmployee(business);
		notify(NotificationType.BOOKING_CONFIRMED, player);
		notify(NotificationType.NEW_BOOKING, player);
		// Yalnız görünen bildirimi okunmuş yapar
		send(player, "/api/notifications/read-all", "").andExpect(status().isNoContent());
		assertUnreadCount(0);

		stopWorking(business);

		list().andExpect(jsonPath("$.items[*].type", contains("BOOKING_CONFIRMED", "REFUND_ISSUED")))
				.andExpect(jsonPath("$.items[*].read", contains(false, false)));
		assertUnreadCount(2);
	}

	@Test
	@DisplayName("İkinci işletmede işe başlayan kişi, ilk işletmenin bildirimlerini görmez (FR-57)")
	void hidesNotificationsOfPreviousJob() throws Exception {
		becomeEmployee(business);
		notify(NotificationType.NEW_BOOKING, player);
		stopWorking(business);
		clock.advance(Duration.ofHours(1));
		Business otherBusiness = testBusinesses.create();
		becomeEmployee(otherBusiness, "222222");

		list().andExpect(jsonPath("$.items", hasSize(0)));
		assertUnreadCount(0);

		notify(NotificationType.BOOKING_CANCELLED_FOR_BUSINESS, player);
		list().andExpect(jsonPath("$.items[*].type", contains("BOOKING_CANCELLED_FOR_BUSINESS")));
		assertUnreadCount(1);
	}

	@Test
	@DisplayName("\"Tümünü okundu say\" önceki işin bildirimlerine dokunmaz (FR-57)")
	void keepsPreviousJobUnread() throws Exception {
		becomeEmployee(business);
		notify(NotificationType.NEW_BOOKING, player);
		stopWorking(business);
		clock.advance(Duration.ofHours(1));
		becomeEmployee(testBusinesses.create(), "222222");

		send(player, "/api/notifications/read-all", "").andExpect(status().isNoContent());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE read_at IS NULL", Integer.class))
				.isEqualTo(1);
	}

	@Test
	@DisplayName("Çalışanın telefonuna oyuncu bildirimi gitmez; kaydı yine yazılır (FR-57)")
	void sendsNoPlayerPushToEmployee() {
		User employee = testBusinesses.hire(business);
		openSession(employee, "calisanin-telefonu");
		openSession(player, "oyuncunun-telefonu");

		notify(NotificationType.BOOKING_CONFIRMED, employee, player);

		await().untilAsserted(() -> assertThat(pushSender.sentTokens()).containsExactly("oyuncunun-telefonu"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class,
				employee.getId())).isEqualTo(1);
	}

	@Test
	@DisplayName("İşletme bildirimi sahibin ve çalışanın telefonuna gider, oyuncuya dönmüş kişininkine gitmez (FR-57)")
	void sendsBusinessPushToStaff() {
		User employee = testBusinesses.hire(business);
		openSession(employee, "calisanin-telefonu");
		openSession(business.getOwner(), "sahibin-telefonu");
		openSession(player, "oyuncunun-telefonu");

		notify(NotificationType.NEW_BOOKING, employee, business.getOwner(), player);

		await().untilAsserted(() -> assertThat(pushSender.sentTokens())
				.containsExactlyInAnyOrder("calisanin-telefonu", "sahibin-telefonu"));
	}

	// Yardımcılar

	/** Olayı, uygulamanın kendisi gibi bir veritabanı işleminin içinde yayınlar. */
	private void notify(NotificationType type, User... recipients) {
		List<Long> recipientIds = List.of(recipients).stream().map(User::getId).toList();
		TestNotificationEvent event = new TestNotificationEvent(type, recipientIds, 40L, "Başlık", "Açıklama");
		transactions.executeWithoutResult(transaction -> eventPublisher.publishEvent(event));
	}

	private void becomeEmployee(Business business) throws Exception {
		becomeEmployee(business, "111111");
	}

	/** Kişinin her davetinin kodu farklıdır. */
	private void becomeEmployee(Business business, String code) throws Exception {
		testInvitations.invite(business, player.getEmail(), code);
		send(player, "/api/invitations/accept-as-player", "{\"code\": \"" + code + "\"}")
				.andExpect(status().isNoContent());
	}

	private void stopWorking(Business business) throws Exception {
		Long jobId = jdbc.queryForObject("SELECT id FROM employees WHERE user_id = ? AND ended_at IS NULL", Long.class,
				player.getId());
		send(business.getOwner(), "/api/business/employees/" + jobId + "/remove", "").andExpect(status().isOk());
	}

	private ResultActions send(User user, String address, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions list() throws Exception {
		return mvc.perform(MockMvcRequestBuilders.get("/api/notifications")
				.header("Authorization", testUsers.login(player)));
	}

	private void assertUnreadCount(int count) throws Exception {
		mvc.perform(MockMvcRequestBuilders.get("/api/notifications/unread-count")
				.header("Authorization", testUsers.login(player)))
				.andExpect(jsonPath("$.count").value(count));
	}

	private void openSession(User user, String fcmToken) {
		testUsers.login(user);
		jdbc.update("UPDATE sessions SET fcm_token = ? WHERE user_id = ?", fcmToken, user.getId());
	}

}
