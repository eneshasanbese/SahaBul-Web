package com.sahabul.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Notification;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.NotificationRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestReviews;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestReviews.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class NotificationApiTest {

	private static final Instant MONDAY = Instant.parse("2026-12-21T09:00:00Z");

	private static final Instant TUESDAY = Instant.parse("2026-12-22T09:00:00Z");

	private static final Instant WEDNESDAY = Instant.parse("2026-12-23T09:00:00Z");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestReviews testReviews;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private User player;

	private String authorization;

	private User otherPlayer;

	private String otherAuthorization;

	@BeforeEach
	void savePlayers() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		authorization = testUsers.login(player);
		otherPlayer = testUsers.create(UserRole.PLAYER);
		otherAuthorization = testUsers.login(otherPlayer);
	}

	// Liste

	@Test
	@DisplayName("Listede bildirimin metni, hedefi, zamanı ve okunup okunmadığı yazar (FR-57)")
	void returnsNotification() throws Exception {
		Notification notification = saveNotification(player, MONDAY);

		// STRICT: fazladan bir alan gelirse test başarısız olur
		list("").andExpect(status().isOk()).andExpect(content().json("""
				{
				  "items": [{
				    "id": %d,
				    "type": "BOOKING_CONFIRMED",
				    "title": "Rezervasyonun kesinleşti",
				    "body": "A Sahası, Cmt 26 Ara, 21:00",
				    "targetType": "BOOKING",
				    "targetId": 40,
				    "pitchId": null,
				    "read": false,
				    "createdAt": "2026-12-21T09:00:00Z"
				  }],
				  "page": 0,
				  "size": 20,
				  "totalItems": 1,
				  "hasNext": false
				}
				""".formatted(notification.getId()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Bildirimler yeniden eskiye sıralanır ve sayfalanır (FR-57)")
	void listsNewestFirst() throws Exception {
		// Kayıt sırası zaman sırasından bilerek farklıdır
		Notification tuesday = saveNotification(player, TUESDAY);
		Notification monday = saveNotification(player, MONDAY);
		Notification wednesday = saveNotification(player, WEDNESDAY);

		ResultActions firstPage = list("?page=0&size=2");
		firstPage.andExpect(jsonPath("$.items[*].id", contains(wednesday.getId().intValue(),
				tuesday.getId().intValue())));
		firstPage.andExpect(jsonPath("$.totalItems").value(3));
		firstPage.andExpect(jsonPath("$.hasNext").value(true));

		ResultActions secondPage = list("?page=1&size=2");
		secondPage.andExpect(jsonPath("$.items[*].id", contains(monday.getId().intValue())));
		secondPage.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("Aynı anda oluşan bildirimlerden son kaydedilen önce gelir (FR-57)")
	void ordersSameTimeById() throws Exception {
		Notification first = saveNotification(player, MONDAY);
		Notification second = saveNotification(player, MONDAY);

		list("").andExpect(jsonPath("$.items[*].id", contains(second.getId().intValue(),
				first.getId().intValue())));
	}

	@Test
	@DisplayName("Yorum bildiriminde sahanın numarası da döner, yorum kaldırılmış olsa bile (FR-57)")
	void returnsPitchOfReview() throws Exception {
		Review review = testReviews.create(player);
		review.setRemovedAt(Instant.now());
		reviewRepository.save(review);
		saveReviewNotification(review);

		list("").andExpect(jsonPath("$.items[0].pitchId").value(review.getBooking().getPitch().getId()));
	}

	@Test
	@DisplayName("Rezervasyonun numarası bir yorumunkiyle aynı olsa da rezervasyon bildiriminde saha dönmez (FR-57)")
	void returnsPitchOnlyForReviews() throws Exception {
		Review review = testReviews.create(player);
		saveReviewNotification(review);
		Notification bookingNotification = newNotification(player, TUESDAY);
		bookingNotification.setTargetId(review.getId());
		notificationRepository.save(bookingNotification);

		// Yeni olan rezervasyon bildirimi listenin başındadır
		list("").andExpect(jsonPath("$.items[0].pitchId").isEmpty());
	}

	@Test
	@DisplayName("Kişi yalnız kendi bildirimlerini görür (FR-57)")
	void returnsOnlyOwnNotifications() throws Exception {
		saveNotification(otherPlayer, MONDAY);

		list("").andExpect(jsonPath("$.items", hasSize(0)));
		assertUnreadCount(authorization, 0);
	}

	@Test
	@DisplayName("Bir sayfada en çok 50 bildirim istenebilir")
	void rejectsLargePage() throws Exception {
		ResultActions response = list("?size=51");

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// Okunmuş yapma

	@Test
	@DisplayName("Listeyi açmak hiçbir bildirimi okunmuş yapmaz (FR-57)")
	void listingKeepsNotificationsUnread() throws Exception {
		saveNotification(player, MONDAY);

		list("");

		assertUnreadCount(authorization, 1);
	}

	@Test
	@DisplayName("Dokunulan bildirim okunmuş olur, diğerleri okunmamış kalır (FR-57)")
	void marksOneAsRead() throws Exception {
		Notification older = saveNotification(player, MONDAY);
		saveNotification(player, TUESDAY);

		markAsRead(older, authorization).andExpect(status().isNoContent());

		assertUnreadCount(authorization, 1);
		// Liste yeniden eskiye sıralıdır: önce okunmamış olan, sonra okunan
		list("").andExpect(jsonPath("$.items[*].read", contains(false, true)));
	}

	@Test
	@DisplayName("Okunmuş bildirime yeniden dokununca okunma zamanı değişmez (FR-57)")
	void keepsFirstReadTime() throws Exception {
		Notification notification = saveNotification(player, MONDAY);
		markAsRead(notification, authorization);
		Instant firstReadAt = readTime(notification);
		clock.advance(Duration.ofHours(1));

		markAsRead(notification, authorization).andExpect(status().isNoContent());

		assertThat(firstReadAt).isNotNull();
		assertThat(readTime(notification)).isEqualTo(firstReadAt);
	}

	@Test
	@DisplayName("Tümünü okundu say, yalnız kişinin kendi bildirimlerini okunmuş yapar (FR-57)")
	void marksAllAsRead() throws Exception {
		saveNotification(player, MONDAY);
		saveNotification(player, TUESDAY);
		saveNotification(otherPlayer, MONDAY);

		markAllAsRead().andExpect(status().isNoContent());

		assertUnreadCount(authorization, 0);
		assertUnreadCount(otherAuthorization, 1);
	}

	@Test
	@DisplayName("Tümünü okundu say, önceden okunmuş bildirimin okunma zamanını değiştirmez (FR-57)")
	void markingAllKeepsFirstReadTime() throws Exception {
		Notification notification = saveNotification(player, MONDAY);
		markAsRead(notification, authorization);
		Instant firstReadAt = readTime(notification);
		clock.advance(Duration.ofHours(1));

		markAllAsRead();

		assertThat(readTime(notification)).isEqualTo(firstReadAt);
	}

	@Test
	@DisplayName("Başkasının bildirimi okunmuş yapılamaz (FR-10, FR-57)")
	void rejectsNotificationOfOtherUser() throws Exception {
		Notification notification = saveNotification(otherPlayer, MONDAY);

		ResultActions response = markAsRead(notification, authorization);

		response.andExpect(status().isNotFound());
		response.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		assertUnreadCount(otherAuthorization, 1);
	}

	// Yetki

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"PLAYER", "OWNER", "EMPLOYEE"})
	@DisplayName("Oyuncu, sahip ve çalışan bildirim adreslerinin hepsini kullanabilir (FR-10)")
	void acceptsRolesWithNotifications(UserRole role) throws Exception {
		player = testUsers.create(role);
		authorization = testUsers.login(player);
		// Kişi yalnız kendi rolünün bildirim türlerini görür
		Notification notification = newNotification(player, MONDAY);
		notification.setType(NotificationType.of(role).getFirst());
		notificationRepository.save(notification);

		list("").andExpect(status().isOk());
		assertUnreadCount(authorization, 1);
		markAsRead(notification, authorization).andExpect(status().isNoContent());
		markAllAsRead().andExpect(status().isNoContent());
		mvc.perform(put("/api/notifications/device-token")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"token": "telefon-1"}
						"""))
				.andExpect(status().isNoContent());
	}

	@ParameterizedTest
	@CsvSource({
			"GET, /api/notifications",
			"GET, /api/notifications/unread-count",
			"POST, /api/notifications/1/read",
			"POST, /api/notifications/read-all",
			"PUT, /api/notifications/device-token"
	})
	@DisplayName("Giriş yapmayan kişi bildirim adreslerini kullanamaz (FR-10)")
	void rejectsAnonymous(String method, String address) throws Exception {
		mvc.perform(request(HttpMethod.valueOf(method), address)).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@CsvSource({
			"GET, /api/notifications",
			"GET, /api/notifications/unread-count",
			"POST, /api/notifications/1/read",
			"POST, /api/notifications/read-all",
			"PUT, /api/notifications/device-token"
	})
	@DisplayName("Yönetici bildirim adreslerini kullanamaz (FR-10)")
	void rejectsAdmin(String method, String address) throws Exception {
		String adminAuthorization = testUsers.login(testUsers.create(UserRole.ADMIN));

		mvc.perform(request(HttpMethod.valueOf(method), address).header("Authorization", adminAuthorization))
				.andExpect(status().isForbidden());
	}

	// Yardımcılar

	private ResultActions list(String query) throws Exception {
		return mvc.perform(get("/api/notifications" + query).header("Authorization", authorization));
	}

	private ResultActions markAsRead(Notification notification, String authorization) throws Exception {
		return mvc.perform(post("/api/notifications/" + notification.getId() + "/read")
				.header("Authorization", authorization));
	}

	private ResultActions markAllAsRead() throws Exception {
		return mvc.perform(post("/api/notifications/read-all").header("Authorization", authorization));
	}

	private void assertUnreadCount(String authorization, int expected) throws Exception {
		mvc.perform(get("/api/notifications/unread-count").header("Authorization", authorization))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.count").value(expected));
	}

	private Instant readTime(Notification notification) {
		return notificationRepository.findById(notification.getId()).orElseThrow().getReadAt();
	}

	private Notification saveNotification(User user, Instant createdAt) {
		return notificationRepository.save(newNotification(user, createdAt));
	}

	private void saveReviewNotification(Review review) {
		Notification notification = newNotification(player, MONDAY);
		notification.setType(NotificationType.REVIEW_REPLIED);
		notification.setTargetType(NotificationTargetType.REVIEW);
		notification.setTargetId(review.getId());
		notificationRepository.save(notification);
	}

	private Notification newNotification(User user, Instant createdAt) {
		Notification notification = new Notification();
		notification.setUser(user);
		notification.setType(NotificationType.BOOKING_CONFIRMED);
		notification.setTitle("Rezervasyonun kesinleşti");
		notification.setBody("A Sahası, Cmt 26 Ara, 21:00");
		notification.setTargetType(NotificationTargetType.BOOKING);
		notification.setTargetId(40L);
		notification.setCreatedAt(createdAt);
		return notification;
	}

}
