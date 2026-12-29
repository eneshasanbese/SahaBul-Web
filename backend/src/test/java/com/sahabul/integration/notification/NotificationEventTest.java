package com.sahabul.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.auth.SessionTokens;
import com.sahabul.entity.Review;
import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IPushSender.Push;
import com.sahabul.support.FakePushSender;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestNotificationEvent;
import com.sahabul.support.TestReviews;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Yayınlanan olaydan sonra iki iş yapılır: bildirim kaydedilir, sonra arka planda telefona gönderilir.
 * Arka plandaki işin bitmesi {@code await()} ile beklenir.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestReviews.class, FakePushSender.class,
		MutableClock.class})
@SpringBootTest
class NotificationEventTest {

	private static final Long BOOKING_ID = 40L;

	@Autowired
	private ApplicationEventPublisher eventPublisher;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private FakePushSender pushSender;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestReviews testReviews;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private SessionRepository sessionRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private User player;

	private User owner;

	@BeforeEach
	void saveUsers() {
		jdbc.execute("TRUNCATE users CASCADE");
		pushSender.reset();
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		owner = testUsers.create(UserRole.OWNER);
	}

	// Kayıt

	@Test
	@DisplayName("Her alıcıya bir bildirim kaydedilir, listede iki kez geçen kişiye de (FR-56)")
	void savesOneRowPerRecipient() {
		publish(bookingEvent(player, owner, player));

		assertThat(countNotifications(player)).isEqualTo(1);
		assertThat(countNotifications(owner)).isEqualTo(1);
	}

	@Test
	@DisplayName("Kayıtta olayın türü, metni ve hedefi yazar, bildirim okunmamıştır (FR-56)")
	void savesEventDetails() {
		publish(bookingEvent(player));

		Map<String, Object> row = jdbc.queryForMap("SELECT * FROM notifications");
		assertThat(row).containsEntry("user_id", player.getId());
		assertThat(row).containsEntry("type", "BOOKING_CONFIRMED");
		assertThat(row).containsEntry("title", "Rezervasyonun kesinleşti");
		assertThat(row).containsEntry("body", "A Sahası, Cmt 26 Ara, 21:00");
		assertThat(row).containsEntry("target_type", "BOOKING");
		assertThat(row).containsEntry("target_id", BOOKING_ID);
		assertThat(row).containsEntry("read_at", null);
	}

	@Test
	@DisplayName("Alıcısı olmayan olay hata vermez, bir şey kaydedilmez")
	void acceptsEventWithoutRecipients() {
		publish(bookingEvent());

		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isZero();
		assertNothingIsSent();
	}

	@Test
	@DisplayName("İşlem geri alınırsa bildirim kaydedilmez ve gönderilmez (FR-56)")
	void doesNothingWhenTransactionIsRolledBack() {
		openSession(player, "telefon-1");

		transactions.executeWithoutResult(transaction -> {
			eventPublisher.publishEvent(bookingEvent(player));
			transaction.setRollbackOnly();
		});

		assertThat(countNotifications(player)).isZero();
		assertNothingIsSent();
	}

	@Test
	@DisplayName("Bildirim kaydedilemezse işlemin kendisi de geri alınır (FR-56)")
	void rollsBackWhenNotificationCannotBeSaved() {
		openSession(player, "telefon-1");
		// Başlık veritabanında en çok 150 karakterdir
		TestNotificationEvent brokenEvent = new TestNotificationEvent(NotificationType.BOOKING_CONFIRMED,
				List.of(player.getId()), BOOKING_ID, "a".repeat(151), "Açıklama");

		assertThrows(DataIntegrityViolationException.class, () -> transactions.executeWithoutResult(transaction -> {
			jdbc.update("UPDATE users SET full_name = 'Yeni Ad' WHERE id = ?", player.getId());
			eventPublisher.publishEvent(brokenEvent);
		}));

		User savedPlayer = userRepository.findById(player.getId()).orElseThrow();
		assertThat(savedPlayer.getFullName()).isEqualTo(player.getFullName());
		assertNothingIsSent();
	}

	@Test
	@DisplayName("Veritabanı işleminin dışında yayınlanan olay sessizce kaybolmaz, hata verir (FR-56)")
	void rejectsEventOutsideTransaction() {
		assertThrows(IllegalStateException.class, () -> eventPublisher.publishEvent(bookingEvent(player)));

		assertThat(countNotifications(player)).isZero();
	}

	// Telefona gönderme

	@Test
	@DisplayName("İşlem, telefona gönderimin bitmesini beklemez (FR-56)")
	void doesNotWaitForPush() {
		openSession(player, "telefon-1");
		pushSender.hold();

		publish(bookingEvent(player));

		// Gönderim hâlâ bekliyor ama publish bitti ve kayıt yazıldı
		assertThat(pushSender.sentPushes()).isEmpty();
		assertThat(countNotifications(player)).isEqualTo(1);

		pushSender.release();
		await().untilAsserted(() -> assertThat(pushSender.sentTokens()).containsExactly("telefon-1"));
	}

	@Test
	@DisplayName("Bildirim, alıcının oturumu açık bütün telefonlarına gider, başkasınınkine gitmez (FR-56)")
	void sendsToAllPhonesOfRecipient() {
		openSession(player, "telefon-1");
		openSession(player, "telefon-2");
		openSession(owner, "sahibin-telefonu");

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentTokens())
				.containsExactlyInAnyOrder("telefon-1", "telefon-2"));
	}

	@Test
	@DisplayName("31 gündür kullanılmayan telefona bildirim gitmez (FR-56)")
	void skipsIdleSession() {
		Session idleSession = openSession(player, "eski-telefon");
		idleSession.setLastUsedAt(Instant.now().minus(Duration.ofDays(31)));
		sessionRepository.save(idleSession);
		openSession(player, "telefon-1");

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentTokens()).containsExactly("telefon-1"));
	}

	@Test
	@DisplayName("Telefon bildiriminde kayıttaki metin, hedef ve bildirimin numarası yazar (FR-56, FR-57)")
	void pushMatchesSavedNotification() {
		openSession(player, "telefon-1");

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(1));
		Push push = pushSender.sentPushes().getFirst();
		assertThat(push.title()).isEqualTo("Rezervasyonun kesinleşti");
		assertThat(push.body()).isEqualTo("A Sahası, Cmt 26 Ara, 21:00");
		assertThat(push.data()).isEqualTo(Map.of(
				"notificationId", lastNotificationId(player).toString(),
				"targetType", "BOOKING",
				"targetId", BOOKING_ID.toString()));
	}

	@Test
	@DisplayName("Aynı kayıt için ikinci bildirim gidince telefona ikincinin numarası yazılır (FR-57)")
	void pushUsesNewestNotification() {
		openSession(player, "telefon-1");
		publish(bookingEvent(player));
		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(1));

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(2));
		assertThat(pushSender.sentPushes().getLast().data())
				.containsEntry("notificationId", lastNotificationId(player).toString());
	}

	@Test
	@DisplayName("Yorum bildiriminde sahanın numarası da gider (FR-57)")
	void sendsPitchOfReview() {
		openSession(player, "telefon-1");
		Review review = testReviews.create(player);

		publish(new TestNotificationEvent(NotificationType.REVIEW_REPLIED, List.of(player.getId()), review.getId(),
				"Yorumuna cevap geldi", "Örnek Halı Saha · A Sahası"));

		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(1));
		assertThat(pushSender.sentPushes().getFirst().data())
				.containsEntry("pitchId", review.getBooking().getPitch().getId().toString());
	}

	@Test
	@DisplayName("Telefona gönderim hata verirse bildirim kaydı durur (FR-56)")
	void keepsNotificationWhenPushFails() {
		openSession(player, "telefon-1");
		pushSender.setFailing(true);

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(1));
		assertThat(countNotifications(player)).isEqualTo(1);
	}

	@Test
	@DisplayName("Telefona gönderilirken veritabanı bağlantısı tutulmaz (FR-56)")
	void sendsOutsideTransaction() {
		openSession(player, "telefon-1");

		publish(bookingEvent(player));

		await().untilAsserted(() -> assertThat(pushSender.sentPushes()).hasSize(1));
		assertThat(pushSender.isCalledInTransaction()).isFalse();
	}

	// Yardımcılar

	private TestNotificationEvent bookingEvent(User... recipients) {
		List<Long> recipientIds = List.of(recipients).stream().map(User::getId).toList();
		return new TestNotificationEvent(NotificationType.BOOKING_CONFIRMED, recipientIds, BOOKING_ID,
				"Rezervasyonun kesinleşti", "A Sahası, Cmt 26 Ara, 21:00");
	}

	/** Olayı, uygulamanın kendisi gibi bir veritabanı işleminin içinde yayınlar. */
	private void publish(TestNotificationEvent event) {
		transactions.executeWithoutResult(transaction -> eventPublisher.publishEvent(event));
	}

	/** Kişinin, FCM anahtarı verilen telefonunda oturum açar. */
	private Session openSession(User user, String fcmToken) {
		Session session = new Session();
		session.setUser(user);
		session.setTokenHash(SessionTokens.hash(fcmToken));
		session.setLastUsedAt(Instant.now());
		session.setFcmToken(fcmToken);
		return sessionRepository.save(session);
	}

	private int countNotifications(User user) {
		return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class,
				user.getId());
	}

	private Long lastNotificationId(User user) {
		return jdbc.queryForObject("SELECT max(id) FROM notifications WHERE user_id = ?", Long.class, user.getId());
	}

	/** Gönderim arka planda çalıştığı için yarım saniye boyunca hiçbir şey gitmediğine bakılır. */
	private void assertNothingIsSent() {
		await().during(Duration.ofMillis(500)).untilAsserted(() -> assertThat(pushSender.sentPushes()).isEmpty());
	}

}
