package com.sahabul.e2e.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Notification;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.NotificationRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.interactions.Actions;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 6: bildirimlerin listelenmesi, okunmuş sayılması ve ilgili sayfanın açılması. */
class NotificationsPageTest extends BrowserTestBase {

	private static final LocalDate TODAY = LocalDate.now(TurkeyTime.ZONE);

	@Autowired
	private NotificationRepository notificationRepository;

	private Business business;

	private Pitch pitch;

	private Booking booking;

	private User player;

	@BeforeEach
	void saveBooking() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		booking = testBusinesses.addBooking(pitch, TurkeyTime.at(TODAY.plusDays(3), 20));
		player = booking.getPlayer();
	}

	@Test
	@DisplayName("Bildirimler yeniden eskiye, gün başlıklarıyla listelenir (FR-57)")
	void listsByDay() {
		save(player, NotificationType.BOOKING_CONFIRMED, booking.getId(), "Eski", TurkeyTime.at(LocalDate.of(2025, 12, 20), 9));
		save(player, NotificationType.BOOKING_CONFIRMED, booking.getId(), "Dünkü", TurkeyTime.at(TODAY.minusDays(1), 23));
		save(player, NotificationType.REFUND_ISSUED, booking.getId(), "Sabahki", TurkeyTime.at(TODAY, 0));
		save(player, NotificationType.BOOKING_CANCELLED, booking.getId(), "Sonraki", TurkeyTime.at(TODAY, 1));

		openNotifications(player);

		// "Bugün" iki bildirim için bir kez yazar
		assertThat(find("list").getText().lines()).containsExactly(
				"Bugün", "Okunmamış", "Sonraki", "Açıklama", "01:00", "Okunmamış", "Sabahki", "Açıklama", "00:00",
				"Dün", "Okunmamış", "Dünkü", "Açıklama", "23:00",
				"20 Aralık 2025", "Okunmamış", "Eski", "Açıklama", "09:00");
	}

	@Test
	@DisplayName("Basılan bildirim okunmuş sayılır ve rezervasyonu açılır; diğeri okunmamış kalır (FR-57)")
	void opensBooking() {
		Notification first = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		Notification second = save(player, NotificationType.REFUND_ISSUED, booking.getId());
		openNotifications(player);
		waitForText("badge-notifications", "2");

		click("notification-" + first.getId());

		waitForAddress("/bookings/" + booking.getId());
		find("booking-detail");
		waitForText("badge-notifications", "1");
		driver.navigate().back();
		find("unread-" + second.getId());
		assertHidden("unread-" + first.getId());
		driver.navigate().refresh();
		find("unread-" + second.getId());
		assertHidden("unread-" + first.getId());
	}

	@Test
	@DisplayName("Yeni sekmede açılan bildirim, ekranda kalan listede de okunmuş görünür")
	void marksAsReadWhenOpenedInNewTab() {
		Notification notification = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		openNotifications(player);
		find("unread-" + notification.getId());

		new Actions(driver).keyDown(Keys.CONTROL).click(find("notification-" + notification.getId()))
				.keyUp(Keys.CONTROL).perform();

		waitUntilGone("unread-" + notification.getId());
		waitUntilGone("badge-notifications");
		waitForAddress("/notifications");
	}

	@Test
	@DisplayName("Bildirimler sayfasını açmak hiçbirini okunmuş yapmaz (FR-57)")
	void keepsUnreadWhenOpened() {
		Notification notification = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		openNotifications(player);
		find("unread-" + notification.getId());

		driver.navigate().refresh();

		find("unread-" + notification.getId());
		waitForText("badge-notifications", "1");
	}

	@Test
	@DisplayName("İlan bildirimi ilanı açar (FR-57)")
	void opensAd() {
		PlayerAd ad = testAds.addWithForward(booking);
		Notification notification = save(player, NotificationType.JOIN_REQUEST_RECEIVED, ad.getId());
		openNotifications(player);

		click("notification-" + notification.getId());

		waitForAddress("/ads/" + ad.getId());
		find("ad-detail");
	}

	@Test
	@DisplayName("Yorum bildirimi sahanın yorumlarını açar (FR-57)")
	void opensReviews() {
		Review review = testBusinesses.addReview(pitch, 5);
		Notification notification = save(business.getOwner(), NotificationType.NEW_REVIEW, review.getId());
		openNotifications(business.getOwner());

		click("notification-" + notification.getId());

		waitForAddress("/pitches/" + pitch.getId() + "/reviews");
		find("review-" + review.getId());
	}

	@Test
	@DisplayName("Çalışan yeni rezervasyon bildiriminden rezervasyonu açar (FR-57)")
	void opensBookingAsEmployee() {
		User employee = testBusinesses.hire(business);
		Notification notification = save(employee, NotificationType.NEW_BOOKING, booking.getId());
		openNotifications(employee);
		waitForText("badge-notifications", "1");

		click("notification-" + notification.getId());

		waitForAddress("/bookings/" + booking.getId());
		find("booking-detail");
	}

	@Test
	@DisplayName("Başvurusu onaylanan sahibe bildirim gelir; bildirim İşletmem'i açar (FR-58)")
	void opensApprovedBusiness() {
		Business pending = testBusinesses.create(BusinessStatus.PENDING);
		loginAs(testUsers.create(UserRole.ADMIN));
		open("/businesses");
		click("business-" + pending.getId());
		click("approve");
		click("confirm");
		waitForText("strip", "onaylandı");

		loginAs(pending.getOwner());
		open("/calendar");
		waitForText("badge-notifications", "1");
		click("menu-notifications");
		waitForText("list", "İşletmen onaylandı");
		click("notification-" + notificationRepository.findAll().getFirst().getId());

		waitForAddress("/account/business");
		waitUntilGone("badge-notifications");
	}

	@Test
	@DisplayName("Reddedilen başvurunun bildirimi, onaysız sahipte başvuru sayfasını açar (FR-57)")
	void opensRejectedApplication() {
		Business rejected = testBusinesses.create(BusinessStatus.REJECTED);
		Notification notification = save(rejected.getOwner(), NotificationType.APPLICATION_DECIDED, rejected.getId());
		openNotifications(rejected.getOwner());

		click("notification-" + notification.getId());

		waitForAddress("/business");
	}

	@Test
	@DisplayName("Tümünü okundu say, listede henüz görünmeyen bildirimleri de okunmuş yapar (FR-57)")
	void marksAllAsRead() {
		Notification oldest = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId(), "En eski",
				TurkeyTime.at(TODAY.minusDays(1), 9));
		// İlk sayfa 20 bildirimdir; en eskisi ona sığmaz
		for (int i = 0; i < 20; i++) {
			Notification newer = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
			newer.setReadAt(Instant.now());
			notificationRepository.save(newer);
		}
		openNotifications(player);
		waitForText("badge-notifications", "1");

		click("read-all");

		waitUntilGone("read-all");
		waitUntilGone("badge-notifications");
		assertThat(notificationRepository.findById(oldest.getId()).orElseThrow().getReadAt()).isNotNull();
	}

	@Test
	@DisplayName("Tümünü okundu say başarısız olursa hata çıkar ve yeniden denenebilir")
	void retriesMarkingAllAsRead() {
		Notification notification = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		openNotifications(player);
		find("unread-" + notification.getId());
		failNextPost();

		click("read-all");
		find("strip-retry");
		find("unread-" + notification.getId());
		click("strip-retry");

		waitUntilGone("unread-" + notification.getId());
		waitUntilGone("read-all");
	}

	@Test
	@DisplayName("Okunduğu kaydedilemeyen bildirim yine açılır; listeye dönünce okunmamış görünür")
	void showsUnreadAgainWhenNotSaved() {
		Notification notification = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		openNotifications(player);
		find("unread-" + notification.getId());
		failNextPost();

		click("notification-" + notification.getId());
		find("booking-detail");
		assertHidden("strip");
		driver.navigate().back();

		find("unread-" + notification.getId());
	}

	@Test
	@DisplayName("Okundu isteği sürerken listeye dönülürse bildirim okunmamış görünmez")
	void keepsReadWhileSaving() {
		Notification opened = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());
		openNotifications(player);
		find("unread-" + opened.getId());
		// Okundu isteği hiç bitmez
		driver.executeScript("""
				const send = window.fetch
				window.fetch = (path, options) =>
					options.method === 'POST' ? new Promise(() => {}) : send(path, options)""");

		click("notification-" + opened.getId());
		find("booking-detail");
		Notification newer = save(player, NotificationType.REFUND_ISSUED, booking.getId());
		driver.navigate().back();

		// Yeni bildirim göründüyse liste yenilenmiştir
		find("unread-" + newer.getId());
		assertHidden("unread-" + opened.getId());
	}

	@Test
	@DisplayName("Başka sekmeden dönünce yeni bildirim ve sayısı görünür")
	void refreshesOnReturn() {
		openNotifications(player);
		find("empty");
		Notification notification = save(player, NotificationType.BOOKING_CONFIRMED, booking.getId());

		// Sekmeye dönünce tarayıcının gönderdiği olay
		driver.executeScript("document.dispatchEvent(new Event('visibilitychange'))");

		find("notification-" + notification.getId());
		waitForText("badge-notifications", "1");
	}

	@Test
	@DisplayName("Bildirimi olmayan oyuncu ve sahip kendilerine uygun yazıyı görür")
	void showsEmptyTexts() {
		openNotifications(player);
		waitForText("empty", "Henüz bildirimin yok");
		waitForText("empty", "Rezervasyon ve ilanlarındaki gelişmeler burada görünür.");
		assertHidden("read-all");

		openNotifications(business.getOwner());
		waitForText("empty", "Rezervasyonlardaki gelişmeler burada görünür.");
	}

	@Test
	@DisplayName("Yönetici Bildirimler'i açamaz; ona bildirim gitmez (FR-75)")
	void keepsAdminOut() {
		openNotifications(testUsers.create(UserRole.ADMIN));

		waitForAddress("/businesses");
		assertHidden("menu-notifications");
	}

	private void openNotifications(User user) {
		loginAs(user);
		open("/notifications");
	}

	private Notification save(User user, NotificationType type, Long targetId) {
		return save(user, type, targetId, "Başlık", Instant.now());
	}

	private Notification save(User user, NotificationType type, Long targetId, String title, Instant createdAt) {
		Notification notification = new Notification();
		notification.setUser(user);
		notification.setType(type);
		notification.setTitle(title);
		notification.setBody("Açıklama");
		notification.setTargetType(type.getTargetType());
		notification.setTargetId(targetId);
		notification.setCreatedAt(createdAt);
		return notificationRepository.save(notification);
	}

	/** Sıradaki kayıt isteği backend'e ulaşmaz; sonrakiler ulaşır. */
	private void failNextPost() {
		driver.executeScript("""
				const send = window.fetch
				window.fetch = async (path, options) => {
					if (options.method !== 'POST') return send(path, options)
					window.fetch = send
					throw new TypeError('Bağlantı yok')
				}""");
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
